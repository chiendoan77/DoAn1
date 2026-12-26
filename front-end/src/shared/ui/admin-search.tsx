"use client";

import { Search } from "lucide-react";
import { Input } from "@/shared/ui/input";

type AdminSearchProps = {
  id: string;
  label: string;
  value: string;
  onChange: (value: string) => void;
};

export function AdminSearch({ id, label, value, onChange }: AdminSearchProps) {
  return (
    <label
      htmlFor={id}
      className="floating w-full max-w-xl text-sm font-semibold text-text"
    >
      <span>{label}</span>
      <Input
        id={id}
        type="search"
        value={value}
        onChange={(event) => onChange(event.target.value)}
        placeholder="Nhập từ khóa..."
        icon={<Search />}
        className="h-11 text-sm"
      />
    </label>
  );
}
