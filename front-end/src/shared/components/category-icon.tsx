import { BriefcaseBusiness, LayoutGrid, Sparkles, Wrench } from "lucide-react";
import type { ComponentProps } from "react";

export function CategoryIcon({
  icon,
  ...props
}: ComponentProps<typeof LayoutGrid> & { icon?: string }) {
  const Icon = icon === "sparkles"
    ? Sparkles
    : icon === "wrench"
      ? Wrench
      : icon === "grid-2x2"
        ? LayoutGrid
        : BriefcaseBusiness;
  return <Icon {...props} />;
}
