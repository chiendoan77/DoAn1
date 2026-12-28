"use client";

import { useEffect, useState } from "react";
import { ApiRequestError } from "@/lib/api";
import type { ServiceCategory } from "@/shared/model/catalog-types";
import { getCategories } from "@/shared/model/categories";

type CategoriesState = {
  categories: ServiceCategory[];
  loading: boolean;
  error: string;
};

export function useCategories() {
  const [state, setState] = useState<CategoriesState>({
    categories: [],
    loading: true,
    error: "",
  });

  useEffect(() => {
    let active = true;
    getCategories()
      .then((categories) => {
        if (active) setState({ categories, loading: false, error: "" });
      })
      .catch((cause: unknown) => {
        if (!active) return;
        const error =
          cause instanceof ApiRequestError || cause instanceof Error
            ? cause.message
            : "Không tải được danh mục dịch vụ.";
        setState({ categories: [], loading: false, error });
      });
    return () => {
      active = false;
    };
  }, []);

  return state;
}
