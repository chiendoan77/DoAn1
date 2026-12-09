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
    <label htmlFor={id} className="grid w-full max-w-xl gap-1.5 text-sm font-semibold text-text">
      {label}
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

function normalizeSearchValue(value: string) {
  return value.normalize("NFD").replace(/[\u0300-\u036f]/g, "").toLocaleLowerCase("vi");
}

export function matchesAdminSearch(query: string, ...values: Array<string | number | null | undefined>) {
  const normalizedQuery = normalizeSearchValue(query.trim());
  if (!normalizedQuery) return true;
  return normalizeSearchValue(values.filter((value) => value !== null && value !== undefined).join(" "))
    .includes(normalizedQuery);
}
