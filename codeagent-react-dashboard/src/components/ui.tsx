import { ArrowRight } from "lucide-react";
import type { ReactNode } from "react";

export type TagTone = "neutral" | "green" | "amber" | "red" | "blue" | "purple";

export function Tag({
  children,
  tone = "neutral",
}: {
  children: ReactNode;
  tone?: TagTone;
}) {
  return (
    <span className={`tag ${tone}`}>
      <i />
      {children}
    </span>
  );
}

export function Section({
  title,
  subtitle,
  action,
  onAction,
}: {
  title: string;
  subtitle: string;
  action: string;
  onAction: () => void;
}) {
  return (
    <div className="sectionhead">
      <div>
        <h2>{title}</h2>
        <p>{subtitle}</p>
      </div>
      <button className="linkbtn" onClick={onAction}>
        {action} <ArrowRight size={14} />
      </button>
    </div>
  );
}
