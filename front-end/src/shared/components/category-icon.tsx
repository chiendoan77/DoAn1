import {
  BriefcaseBusiness,
  Car,
  Droplets,
  Hammer,
  House,
  LayoutGrid,
  Leaf,
  Paintbrush,
  PawPrint,
  PlugZap,
  Snowflake,
  Sparkles,
  Truck,
  Wrench,
} from "lucide-react";
import type { ComponentProps } from "react";

export const categoryIconOptions = [
  { value: "sparkles", label: "Lấp lánh", Icon: Sparkles },
  { value: "house", label: "Nhà cửa", Icon: House },
  { value: "wrench", label: "Dụng cụ", Icon: Wrench },
  { value: "hammer", label: "Sửa chữa", Icon: Hammer },
  { value: "plug-zap", label: "Điện nước", Icon: PlugZap },
  { value: "snowflake", label: "Điện lạnh", Icon: Snowflake },
  { value: "droplets", label: "Vệ sinh nước", Icon: Droplets },
  { value: "paintbrush", label: "Sơn sửa", Icon: Paintbrush },
  { value: "leaf", label: "Làm vườn", Icon: Leaf },
  { value: "car", label: "Ô tô", Icon: Car },
  { value: "truck", label: "Vận chuyển", Icon: Truck },
  { value: "paw-print", label: "Thú cưng", Icon: PawPrint },
  { value: "grid-2x2", label: "Lưới", Icon: LayoutGrid },
  { value: "briefcase-business", label: "Dịch vụ", Icon: BriefcaseBusiness },
] as const;

export function CategoryIcon({
  icon,
  ...props
}: ComponentProps<typeof LayoutGrid> & { icon?: string }) {
  const Icon =
    categoryIconOptions.find((option) => option.value === icon)?.Icon ??
    BriefcaseBusiness;
  return <Icon {...props} />;
}
