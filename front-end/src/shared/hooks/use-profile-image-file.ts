"use client";

import { useCallback, useEffect, useRef, useState } from "react";

export function useProfileImageFile() {
  const [file, setFile] = useState<File | null>(null);
  const [previewUrl, setPreviewUrl] = useState<string | null>(null);
  const previewRef = useRef<string | null>(null);

  const selectFile = useCallback((selected: File | null) => {
    if (previewRef.current && typeof URL.revokeObjectURL === "function") {
      URL.revokeObjectURL(previewRef.current);
    }
    const preview =
      selected && typeof URL.createObjectURL === "function"
        ? URL.createObjectURL(selected)
        : null;
    previewRef.current = preview;
    setFile(selected);
    setPreviewUrl(preview);
  }, []);

  useEffect(
    () => () => {
      if (previewRef.current && typeof URL.revokeObjectURL === "function") {
        URL.revokeObjectURL(previewRef.current);
      }
    },
    [],
  );

  return { file, previewUrl, selectFile };
}
