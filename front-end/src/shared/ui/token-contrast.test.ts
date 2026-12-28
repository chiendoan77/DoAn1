import fs from "node:fs";
import path from "node:path";
import { describe, expect, it } from "vitest";

function rgb(hex: string): [number, number, number] {
  const value = hex.replace("#", "");
  return [
    parseInt(value.slice(0, 2), 16),
    parseInt(value.slice(2, 4), 16),
    parseInt(value.slice(4, 6), 16),
  ];
}

function luminance(hex: string): number {
  const channels = rgb(hex).map((channel) => {
    const normalized = channel / 255;
    return normalized <= 0.03928
      ? normalized / 12.92
      : Math.pow((normalized + 0.055) / 1.055, 2.4);
  });
  return 0.2126 * channels[0] + 0.7152 * channels[1] + 0.0722 * channels[2];
}

function contrast(first: string, second: string): number {
  const lighter = Math.max(luminance(first), luminance(second));
  const darker = Math.min(luminance(first), luminance(second));
  return (lighter + 0.05) / (darker + 0.05);
}

describe("design tokens", () => {
  it("đạt tương phản cho cặp chữ, viền điều khiển và focus", () => {
    const pairs = [
      ["--color-text", "#ffffff", "chữ chính", "trắng", 4.5],
      ["--color-muted", "#ffffff", "chữ phụ", "trắng", 4.5],
      ["--color-border-control", "#ffffff", "viền ô nhập", "trắng", 3],
      ["--color-focus", "#ffffff", "vòng focus", "trắng", 3],
      ["--color-brand-600", "#ffffff", "nút chính", "trắng", 4.5],
      ["--color-danger", "#ffffff", "trạng thái nguy hiểm", "trắng", 4.5],
      ["--color-success", "#ffffff", "trạng thái thành công", "trắng", 4.5],
      [
        "--color-warning",
        "#fdf1d8",
        "trạng thái cảnh báo",
        "nền cảnh báo",
        4.5,
      ],
      ["--color-info", "#e5f1f9", "trạng thái thông tin", "nền thông tin", 4.5],
    ] as const;

    const failures = pairs.flatMap(
      ([name, background, label, backgroundLabel, minimum]) => {
        const css = fs.readFileSync(
          path.resolve(process.cwd(), "src/app/globals.css"),
          "utf8",
        );
        const match = css.match(new RegExp(`${name}:\\s*(#[0-9a-fA-F]{6})`));
        if (!match) return [`Thiếu token ${name} cho ${label}`];
        const ratio = contrast(match[1], background);
        return ratio >= minimum
          ? []
          : [
              `${label} trên ${backgroundLabel}: ${ratio.toFixed(2)}:1, cần ${minimum}:1`,
            ];
      },
    );

    expect(failures).toEqual([]);
  });

  it("không còn mã hex trong src ngoài globals.css và ngoại lệ rõ ràng", () => {
    const src = path.resolve(process.cwd(), "src");
    const offenders: string[] = [];
    const walk = (directory: string) => {
      for (const entry of fs.readdirSync(directory, { withFileTypes: true })) {
        const full = path.join(directory, entry.name);
        if (entry.isDirectory()) {
          walk(full);
        } else if (
          /\.(css|tsx)$/.test(entry.name) &&
          !full.endsWith("globals.css") &&
          !entry.name.endsWith(".test.tsx")
        ) {
          const content = fs.readFileSync(full, "utf8");
          if (/#[0-9a-fA-F]{6}\b/.test(content))
            offenders.push(path.relative(src, full));
        }
      }
    };
    walk(src);
    expect(offenders).toEqual([]);
  });
});
