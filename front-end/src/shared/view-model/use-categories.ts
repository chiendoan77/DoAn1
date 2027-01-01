"use client";

import { useEffect, useState } from "react";
import type { ServiceCategory } from "@/shared/model/catalog-types";
import { getCategories } from "@/shared/model/categories";

export type CategoriesState = {
  categories: ServiceCategory[];
  loading: boolean;
  error: string;
};

export function useCategories(enabled = true) {
  const [state, setState] = useState<CategoriesState>({
    categories: [],
    loading: true,
    error: "",
  });

  useEffect(() => {
    if (!enabled) return;
    let active = true;
    getCategories()
      .then((categories) => {
        if (active) setState({ categories, loading: false, error: "" });
      })
      .catch((cause: unknown) => {
        if (!active) return;
        const error =
          cause instanceof Error
            ? cause.message
            : "Không tải được danh mục dịch vụ.";
        setState({ categories: [], loading: false, error });
      });
    return () => {
      active = false;
    };
  }, [enabled]);

  return state;
}
