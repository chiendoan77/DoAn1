import { forwardRef, TextareaHTMLAttributes } from "react";

type Props = TextareaHTMLAttributes<HTMLTextAreaElement> & {
  invalid?: boolean;
};

export const Textarea = forwardRef<HTMLTextAreaElement, Props>(
  function Textarea({ invalid = false, className = "", ...props }, ref) {
    return (
      <>
        <textarea
          {...props}
          ref={ref}
          aria-invalid={invalid || props["aria-invalid"]}
          className={
            className ||
            "min-h-24 w-full resize-y rounded-md border bg-surface px-3 py-3 text-text"
          }
        />
        <span aria-hidden="true" className="character-count">
          {String(props.value ?? "").length}
          {props.maxLength ? "/" + props.maxLength : " ký tự"}
        </span>
      </>
    );
  },
);
