type Tab = { id: string; label: string };

type Props = {
  tabs: Tab[];
  value: string;
  onChange: (value: string) => void;
  label: string;
};

export function Tabs({ tabs, value, onChange, label }: Props) {
  return (
    <div
      role="tablist"
      aria-label={label}
      className="flex gap-2 overflow-x-auto border-b border-border"
    >
      {tabs.map((tab) => (
        <button
          key={tab.id}
          type="button"
          role="tab"
          aria-selected={value === tab.id}
          onClick={() => onChange(tab.id)}
          className={`min-h-11 border-0 border-b-2 px-4 py-2 text-sm font-semibold whitespace-nowrap ${
            value === tab.id
              ? "border-brand-600 text-text"
              : "border-transparent text-muted"
          }`}
        >
          {tab.label}
        </button>
      ))}
    </div>
  );
}
