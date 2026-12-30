package bytecrypt.server;

import bytecrypt.api.HeroBrain;
import bytecrypt.engine.JsonUtil;

import javax.tools.*;
import java.io.*;
import java.net.URI;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class JavaBrainCompiler {
    public record CompileDiagnostic(long line, long column, String kind, String message) {}

    public record CompileResult(boolean success, HeroBrain brain, List<CompileDiagnostic> diagnostics, long compileMs) {
        public String diagnosticsJson() {
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < diagnostics.size(); i++) {
                CompileDiagnostic d = diagnostics.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"line\":").append(d.line())
                  .append(",\"column\":").append(d.column())
                  .append(",\"kind\":").append(JsonUtil.escape(d.kind()))
                  .append(",\"message\":").append(JsonUtil.escape(d.message())).append('}');
            }
            sb.append(']');
            return sb.toString();
        }
    }

    private static final List<Pattern> FORBIDDEN_PATTERNS = List.of(
        Pattern.compile("\\bjava\\.io\\b"),
        Pattern.compile("\\bjava\\.nio\\b"),
        Pattern.compile("\\bjava\\.net\\b"),
        Pattern.compile("\\bjava\\.lang\\.reflect\\b"),
        Pattern.compile("\\bjavax\\.script\\b"),
        Pattern.compile("\\bProcessBuilder\\b"),
        Pattern.compile("\\bRuntime\\s*\\."),
        Pattern.compile("\\bSystem\\s*\\.\\s*(exit|load|loadLibrary|setProperty|getenv|console)"),
        Pattern.compile("\\bClassLoader\\b"),
        Pattern.compile("\\bClass\\s*\\.\\s*forName\\b"),
        Pattern.compile("\\bnew\\s+Thread\\b"),
        Pattern.compile("\\bThread\\s*\\.\\s*sleep\\b"),
        Pattern.compile("\\bUnsafe\\b")
    );

    public static CompileResult compile(String sourceCode) {
        long start = System.currentTimeMillis();
        List<CompileDiagnostic> diags = new ArrayList<>();

        if (sourceCode == null || sourceCode.isBlank()) {
            diags.add(new CompileDiagnostic(1, 1, "ERROR", "Source code is empty."));
            return new CompileResult(false, null, diags, 0);
        }

        // Security check line-by-line
        String[] lines = sourceCode.split("\\r?\\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            for (Pattern p : FORBIDDEN_PATTERNS) {
                Matcher m = p.matcher(line);
                if (m.find()) {
                    diags.add(new CompileDiagnostic(i + 1, m.start() + 1, "ERROR",
                        "Sandbox restriction: '" + m.group() + "' is not permitted in PlayerBrain."));
                }
            }
        }
        if (!diags.isEmpty()) {
            return new CompileResult(false, null, diags, System.currentTimeMillis() - start);
        }

        // Determine class name (default PlayerBrain)
        String className = "PlayerBrain";
        Matcher clsMatcher = Pattern.compile("public\\s+class\\s+([A-Za-z_][A-Za-z0-9_]*)").matcher(sourceCode);
        if (clsMatcher.find()) {
            className = clsMatcher.group(1);
        }

        // Extract optional package name
        String pkgPrefix = "";
        Matcher pkgMatcher = Pattern.compile("(?m)^\\s*package\\s+([a-zA-Z0-9_.]+)\\s*;").matcher(sourceCode);
        if (pkgMatcher.find()) {
            pkgPrefix = pkgMatcher.group(1) + ".";
        }
        String fullClassName = pkgPrefix + className;

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            diags.add(new CompileDiagnostic(1, 1, "ERROR",
                "JDK JavaCompiler unavailable. Make sure the server runs with a full JDK (e.g. JDK 21)."));
            return new CompileResult(false, null, diags, System.currentTimeMillis() - start);
        }

        DiagnosticCollector<JavaFileObject> collector = new DiagnosticCollector<>();
        StandardJavaFileManager stdManager = compiler.getStandardFileManager(collector, Locale.ROOT, null);
        InMemoryFileManager fileManager = new InMemoryFileManager(stdManager);

        JavaFileObject sourceObj = new InMemorySource(className, sourceCode);
        String classpath = System.getProperty("java.class.path");
        List<String> options = List.of("-classpath", classpath, "-Xlint:none");

        JavaCompiler.CompilationTask task = compiler.getTask(
            null, fileManager, collector, options, null, List.of(sourceObj)
        );
        Boolean ok = task.call();

        for (Diagnostic<? extends JavaFileObject> d : collector.getDiagnostics()) {
            if (d.getKind() == Diagnostic.Kind.ERROR || d.getKind() == Diagnostic.Kind.WARNING) {
                diags.add(new CompileDiagnostic(
                    Math.max(1, d.getLineNumber()),
                    Math.max(1, d.getColumnNumber()),
                    d.getKind().name(),
                    d.getMessage(Locale.ROOT)
                ));
            }
        }

        if (!Boolean.TRUE.equals(ok)) {
            return new CompileResult(false, null, diags, System.currentTimeMillis() - start);
        }

        try {
            InMemoryClassLoader loader = new InMemoryClassLoader(
                JavaBrainCompiler.class.getClassLoader(), fileManager.getCompiledBytes()
            );
            Class<?> clazz = loader.loadClass(fullClassName);
            if (!HeroBrain.class.isAssignableFrom(clazz)) {
                diags.add(new CompileDiagnostic(1, 1, "ERROR",
                    "Class '" + fullClassName + "' must implement bytecrypt.api.HeroBrain."));
                return new CompileResult(false, null, diags, System.currentTimeMillis() - start);
            }
            HeroBrain brain = (HeroBrain) clazz.getDeclaredConstructor().newInstance();
            return new CompileResult(true, brain, diags, System.currentTimeMillis() - start);
        } catch (Exception e) {
            diags.add(new CompileDiagnostic(1, 1, "ERROR",
                "Failed to instantiate " + fullClassName + ": " + e.getMessage()));
            return new CompileResult(false, null, diags, System.currentTimeMillis() - start);
        }
    }

    private static final class InMemorySource extends SimpleJavaFileObject {
        private final String code;

        InMemorySource(String className, String code) {
            super(URI.create("string:///" + className.replace('.', '/') + Kind.SOURCE.extension), Kind.SOURCE);
            this.code = code;
        }

        @Override
        public CharSequence getCharContent(boolean ignoreEncodingErrors) {
            return code;
        }
    }

    private static final class InMemoryClassOutput extends SimpleJavaFileObject {
        private final ByteArrayOutputStream baos = new ByteArrayOutputStream();

        InMemoryClassOutput(String className, Kind kind) {
            super(URI.create("mem:///" + className.replace('.', '/') + kind.extension), kind);
        }

        @Override
        public OutputStream openOutputStream() {
            return baos;
        }

        byte[] getBytes() {
            return baos.toByteArray();
        }
    }

    private static final class InMemoryFileManager extends ForwardingJavaFileManager<StandardJavaFileManager> {
        private final Map<String, InMemoryClassOutput> outputs = new LinkedHashMap<>();

        InMemoryFileManager(StandardJavaFileManager fileManager) {
            super(fileManager);
        }

        @Override
        public JavaFileObject getJavaFileForOutput(Location location, String className, JavaFileObject.Kind kind, FileObject sibling) {
            InMemoryClassOutput out = new InMemoryClassOutput(className, kind);
            outputs.put(className, out);
            return out;
        }

        Map<String, byte[]> getCompiledBytes() {
            Map<String, byte[]> map = new HashMap<>();
            for (var entry : outputs.entrySet()) {
                map.put(entry.getKey(), entry.getValue().getBytes());
            }
            return map;
        }
    }

    private static final class InMemoryClassLoader extends ClassLoader {
        private final Map<String, byte[]> classBytes;

        InMemoryClassLoader(ClassLoader parent, Map<String, byte[]> classBytes) {
            super(parent);
            this.classBytes = classBytes;
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            byte[] bytes = classBytes.get(name);
            if (bytes != null) {
                return defineClass(name, bytes, 0, bytes.length);
            }
            return super.findClass(name);
        }
    }
}
