"use client";

import { useId, useState, type SelectHTMLAttributes } from "react";
import { createPortal } from "react-dom";
import { Check } from "lucide-react";
import { Dialog } from "./dialog";

type Props = SelectHTMLAttributes<HTMLSelectElement> & { invalid?: boolean };

export function Select({ invalid, className = "", children, ...props }: Props) {
  const id = useId();
  const [control, setControl] = useState<HTMLSelectElement | null>(null);
  const title =
    control?.getAttribute("aria-label") ||
    control?.labels?.[0]?.firstChild?.textContent?.trim() ||
    "Chọn một mục";

  function open(element: HTMLSelectElement) {
    element.focus();
    setControl(element);
  }

  return (
    <>
      <select
        {...props}
        aria-invalid={invalid || props["aria-invalid"]}
        aria-expanded={!!control}
        onPointerDown={(event) => {
          if (event.button !== 0 || props.disabled) return;
          event.preventDefault();
          open(event.currentTarget);
        }}
        onKeyDown={(event) => {
          if (["Enter", " ", "ArrowUp", "ArrowDown"].includes(event.key)) {
            event.preventDefault();
            open(event.currentTarget);
          }
        }}
        className={
          className ||
          "h-12 w-full rounded-md border bg-surface px-3 text-base text-text"
        }
      >
        {children}
      </select>
      {control &&
        createPortal(
          <Dialog open id={id} title={title} onClose={() => setControl(null)}>
            <div className="choice-list">
              {Array.from(control.options, (option) => (
                <button
                  key={option.index}
                  type="button"
                  disabled={option.disabled}
                  aria-pressed={option.selected}
                  onClick={() => {
                    if (!option.selected) {
                      control.selectedIndex = option.index;
                      control.dispatchEvent(
                        new Event("change", { bubbles: true }),
                      );
                    }
                    setControl(null);
                  }}
                >
                  {option.text}
                  {option.selected && <Check size={18} aria-hidden />}
                </button>
              ))}
              <button
                type="button"
                className="action cancel mt-3"
                onClick={() => setControl(null)}
              >
                Đóng
              </button>
            </div>
          </Dialog>,
          document.body,
        )}
    </>
  );
}
