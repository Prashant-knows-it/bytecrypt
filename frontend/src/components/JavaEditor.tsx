import React, { useEffect, useRef } from 'react';
import { EditorState } from '@codemirror/state';
import { EditorView, keymap } from '@codemirror/view';
import { basicSetup } from 'codemirror';
import { java } from '@codemirror/lang-java';
import { oneDark } from '@codemirror/theme-one-dark';
import { autocompletion, CompletionContext } from '@codemirror/autocomplete';
import { setDiagnostics, Diagnostic } from '@codemirror/lint';
import { EDITOR_COMPLETIONS } from '../apiDocs';
import { CompileDiagnostic } from '../types';

interface JavaEditorProps {
  value: string;
  onChange: (code: string) => void;
  onRunShortcut: () => void;
  diagnostics: CompileDiagnostic[];
}

function byteCryptCompletions(context: CompletionContext) {
  const word = context.matchBefore(/[\w.]+/);
  if (!word || (word.from === word.to && !context.explicit)) return null;
  const text = word.text;
  const options = EDITOR_COMPLETIONS.filter((item) =>
    item.label.toLowerCase().includes(text.toLowerCase())
  );
  if (options.length === 0) return null;
  return {
    from: word.from,
    options,
  };
}

export const JavaEditor: React.FC<JavaEditorProps> = React.memo(({
  value,
  onChange,
  onRunShortcut,
  diagnostics,
}) => {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const viewRef = useRef<EditorView | null>(null);
  const onChangeRef = useRef(onChange);
  const onRunRef = useRef(onRunShortcut);

  onChangeRef.current = onChange;
  onRunRef.current = onRunShortcut;

  useEffect(() => {
    if (!containerRef.current) return;

    const runKeymap = keymap.of([
      {
        key: 'Mod-Enter',
        run: () => {
          onRunRef.current();
          return true;
        },
      },
    ]);

    const customTheme = EditorView.theme(
      {
        '&': {
          backgroundColor: '#080d1a',
          color: '#e2e8f0',
          height: '100%',
        },
        '.cm-gutters': {
          backgroundColor: '#060a14',
          color: '#475569',
          borderRight: '1px solid rgba(56, 189, 248, 0.14)',
        },
        '.cm-activeLineGutter': {
          backgroundColor: 'rgba(5, 217, 232, 0.1)',
          color: '#05d9e8',
        },
        '.cm-activeLine': {
          backgroundColor: 'rgba(5, 217, 232, 0.055)',
        },
        '.cm-cursor': {
          borderLeftColor: '#05d9e8',
          borderLeftWidth: '2px',
        },
        '.cm-tooltip.cm-tooltip-autocomplete': {
          backgroundColor: '#0b1122',
          border: '1px solid rgba(5, 217, 232, 0.4)',
          borderRadius: '8px',
        },
      },
      { dark: true }
    );

    const state = EditorState.create({
      doc: value,
      extensions: [
        runKeymap,
        basicSetup,
        java(),
        oneDark,
        customTheme,
        autocompletion({ override: [byteCryptCompletions] }),
        EditorView.updateListener.of((update) => {
          if (update.docChanged) {
            onChangeRef.current(update.state.doc.toString());
          }
        }),
      ],
    });

    const view = new EditorView({
      state,
      parent: containerRef.current,
    });
    viewRef.current = view;

    return () => {
      view.destroy();
      viewRef.current = null;
    };
  }, []);

  // Sync external preset/snippet changes into CodeMirror without resetting cursor unnecessarily
  useEffect(() => {
    const view = viewRef.current;
    if (!view) return;
    const current = view.state.doc.toString();
    if (current !== value) {
      view.dispatch({
        changes: { from: 0, to: current.length, insert: value },
      });
    }
  }, [value]);

  // Apply real javac diagnostics inline
  useEffect(() => {
    const view = viewRef.current;
    if (!view) return;
    const doc = view.state.doc;
    const cmDiags: Diagnostic[] = diagnostics.map((d) => {
      const lineNum = Math.max(1, Math.min(doc.lines, d.line));
      const lineObj = doc.line(lineNum);
      const from = Math.min(lineObj.to, lineObj.from + Math.max(0, d.column - 1));
      const to = Math.min(lineObj.to, Math.max(from + 1, lineObj.to));
      return {
        from,
        to,
        severity: d.kind === 'WARNING' ? 'warning' : 'error',
        message: d.message,
      };
    });
    view.dispatch(setDiagnostics(view.state, cmDiags));
  }, [diagnostics]);

  return <div ref={containerRef} className="editor-wrap" />;
});
