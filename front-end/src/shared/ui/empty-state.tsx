import { ReactNode } from "react";

type Props = {
  icon?: ReactNode;
  title: string;
  action?: ReactNode;
};

export function EmptyState({ icon, title, action }: Props) {
  return (
    <section
      className="empty-art rounded-lg border border-border bg-surface p-8 text-center"
      role="status"
    >
      {icon && <div className="sr-only">{icon}</div>}
      <p className="text-base text-text">{title}</p>
      {action && <div className="mt-4">{action}</div>}
    </section>
  );
}
