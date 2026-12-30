import React, { useState } from 'react';
import { API_DOCS, ApiDocEntry } from '../apiDocs';
import { Lock, Unlock, Copy, Check } from 'lucide-react';

interface ApiDocsPanelProps {
  heroLevel: number;
  sandboxUnlock: boolean;
  onInsertSnippet: (snippet: string) => void;
}

const CATEGORIES: ApiDocEntry['category'][] = [
  'Movement',
  'Combat & Abilities',
  'Potions & Buffs',
  'World Sensors',
  'Environment & Debug',
];

export const ApiDocsPanel: React.FC<ApiDocsPanelProps> = ({
  heroLevel,
  sandboxUnlock,
  onInsertSnippet,
}) => {
  const [query, setQuery] = useState('');
  const [activeCat, setActiveCat] = useState<string>('ALL');
  const [copiedSig, setCopiedSig] = useState<string | null>(null);

  const filtered = API_DOCS.filter((d) => {
    if (activeCat !== 'ALL' && d.category !== activeCat) return false;
    if (!query.trim()) return true;
    const q = query.toLowerCase();
    return (
      d.signature.toLowerCase().includes(q) ||
      d.description.toLowerCase().includes(q) ||
      d.category.toLowerCase().includes(q)
    );
  });

  const handleCopy = (entry: ApiDocEntry) => {
    navigator.clipboard?.writeText(entry.snippet).catch(() => {});
    setCopiedSig(entry.signature);
    setTimeout(() => setCopiedSig(null), 1300);
  };

  return (
    <div className="docs-scroll">
      <input
        className="docs-search"
        placeholder="Search Java API (e.g. dash, potion, dangerAt, pylon)..."
        value={query}
        onChange={(e) => setQuery(e.target.value)}
      />

      <div style={{ display: 'flex', flexWrap: 'wrap', gap: 5 }}>
        <button
          className={`toggle-btn ${activeCat === 'ALL' ? 'on' : ''}`}
          onClick={() => setActiveCat('ALL')}
        >
          All
        </button>
        {CATEGORIES.map((c) => (
          <button
            key={c}
            className={`toggle-btn ${activeCat === c ? 'on' : ''}`}
            onClick={() => setActiveCat(c)}
          >
            {c}
          </button>
        ))}
      </div>

      {filtered.map((entry) => {
        const unlocked = !entry.reqLevel || sandboxUnlock || heroLevel >= entry.reqLevel;
        return (
          <div
            key={entry.signature}
            className="doc-card"
            style={{ opacity: unlocked ? 1 : 0.65 }}
          >
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8 }}>
              <span className="doc-sig">{entry.signature}</span>
              {entry.reqLevel && (
                <span
                  style={{
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: 4,
                    fontSize: 10,
                    fontFamily: 'var(--font-mono)',
                    padding: '2px 7px',
                    borderRadius: 5,
                    background: unlocked ? 'rgba(0,255,159,0.12)' : 'rgba(249,200,14,0.12)',
                    color: unlocked ? '#00ff9f' : '#f9c80e',
                  }}
                >
                  {unlocked ? <Unlock size={10} /> : <Lock size={10} />}
                  LV {entry.reqLevel}
                </span>
              )}
            </div>
            <div className="doc-desc">{entry.description}</div>
            <div className="doc-actions">
              <span style={{ fontSize: 10, color: '#64748b', fontFamily: 'var(--font-mono)' }}>
                {entry.category}
              </span>
              <div style={{ display: 'flex', gap: 6 }}>
                <button className="insert-btn" onClick={() => handleCopy(entry)}>
                  {copiedSig === entry.signature ? (
                    <span style={{ display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                      <Check size={10} /> Copied
                    </span>
                  ) : (
                    <span style={{ display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                      <Copy size={10} /> Copy
                    </span>
                  )}
                </button>
                <button className="insert-btn" onClick={() => onInsertSnippet(entry.snippet)}>
                  + Insert
                </button>
              </div>
            </div>
          </div>
        );
      })}
    </div>
  );
};
