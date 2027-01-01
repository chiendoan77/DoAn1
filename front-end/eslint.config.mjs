import { defineConfig, globalIgnores } from "eslint/config";
import nextVitals from "eslint-config-next/core-web-vitals";
import nextTs from "eslint-config-next/typescript";

const eslintConfig = defineConfig([
  ...nextVitals,
  ...nextTs,
  {
    files: ["src/{features/*,shared}/{view,view-model}/**/*.{ts,tsx}", "src/shared/{components,layout,ui}/**/*.tsx"],
    ignores: ["**/*.test.*"],
    rules: {
      "no-restricted-imports": ["error", {
        paths: [{
          name: "@/lib/client/api",
          importNames: ["apiRequest", "uploadProfileImage"],
          message: "Gọi API trong Model của tính năng hoặc shared/model.",
        }],
      }],
      "no-restricted-globals": ["error", { name: "fetch", message: "Đặt request trong Model." }],
    },
  },
  {
    files: ["src/{features/*,shared}/view/**/*.tsx"],
    ignores: ["**/*.test.*"],
    rules: {
      "no-restricted-syntax": ["error", {
        selector: "ImportDeclaration[importKind!='type'][source.value=/\\/model\\//]",
        message: "View nhận dữ liệu và thao tác từ ViewModel. Dùng import type cho kiểu dữ liệu.",
      }],
    },
  },
  {
    files: ["src/{features/*,shared}/model/**/*.ts"],
    ignores: ["**/*.test.*"],
    rules: {
      "no-restricted-imports": ["error", {
        patterns: ["react", "react/*", "next/*", "**/view/**", "**/view-model/**", "**/ui/**"],
      }],
    },
  },
  // Override default ignores of eslint-config-next.
  globalIgnores([
    // Default ignores of eslint-config-next:
    ".next/**",
    "out/**",
    "build/**",
    "playwright-report/**",
    "test-results/**",
    "next-env.d.ts",
  ]),
]);

export default eslintConfig;
