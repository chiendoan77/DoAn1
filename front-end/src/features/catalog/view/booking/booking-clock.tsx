"use client";

import { useState, type PointerEvent } from "react";
import { Clock3 } from "lucide-react";
import styles from "./booking-clock.module.css";

const pad = (n: number) => String(n).padStart(2, "0");

export function BookingClock({
  value,
  onChange,
}: {
  value: string;
  onChange: (value: string) => void;
}) {
  const [minutesMode, setMinutesMode] = useState(false);
  const [date, time] = value.split("T");
  const [hour, minute] = (time || "00:00").split(":").map(Number);
  const pm = hour >= 12;
  const steps = minutesMode ? 60 : 12;
  const position = minutesMode ? minute : hour % 12;

  function change(h: number, m: number) {
    onChange(date + "T" + pad(h) + ":" + pad(m));
  }

  function rotate(event: PointerEvent<HTMLDivElement>) {
    const box = event.currentTarget.getBoundingClientRect();
    const x = event.clientX - box.left - box.width / 2;
    const y = event.clientY - box.top - box.height / 2;
    if (Math.hypot(x, y) < 12) return;
    const step =
      (Math.round((Math.atan2(x, -y) * steps) / (2 * Math.PI)) + steps) % steps;
    if (minutesMode) change(hour, step);
    else change(step + (pm ? 12 : 0), minute);
  }

  return (
    <details className={styles.clock}>
      <summary>
        <Clock3 size={16} /> Chỉnh giờ bằng đồng hồ
      </summary>
      {!time ? (
        <p className="mt-2 text-sm text-muted">
          Chọn ngày và giờ hẹn ở trên để xoay kim.
        </p>
      ) : (
        <div className={styles.panel}>
          <div
            className={styles.face}
            data-pm={pm}
            aria-hidden
            onPointerDown={(event) => {
              event.currentTarget.setPointerCapture(event.pointerId);
              rotate(event);
            }}
            onPointerMove={(event) => {
              if (event.currentTarget.hasPointerCapture(event.pointerId))
                rotate(event);
            }}
          >
            {Array.from({ length: 12 }, (_, i) => (
              <span
                key={i}
                style={{
                  transform: `rotate(${i * 30}deg) translateY(-68px) rotate(${-i * 30}deg)`,
                }}
              >
                {minutesMode ? pad(i * 5) : i || 12}
              </span>
            ))}
            <i style={{ rotate: (position * 360) / steps + "deg" }} />
          </div>
          <div className="grid gap-3">
            <div className="flex items-center gap-1">
              <button
                type="button"
                aria-label="Chỉnh giờ"
                aria-pressed={!minutesMode}
                onClick={() => setMinutesMode(false)}
              >
                {pad(hour % 12 || 12)}
              </button>
              :
              <button
                type="button"
                aria-label="Chỉnh phút"
                aria-pressed={minutesMode}
                onClick={() => setMinutesMode(true)}
              >
                {pad(minute)}
              </button>
            </div>
            <div className="flex justify-between">
              <button
                type="button"
                aria-pressed={!pm}
                onClick={() => change(hour % 12, minute)}
              >
                AM
              </button>
              <button
                type="button"
                aria-pressed={pm}
                onClick={() => change((hour % 12) + 12, minute)}
              >
                PM
              </button>
            </div>
          </div>
        </div>
      )}
    </details>
  );
}
