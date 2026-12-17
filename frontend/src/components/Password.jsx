import React, { useId, useState } from "react";
import { Eye, EyeOff } from "lucide-react";

export default function Password({ label, ...props }) {
  const id = useId();
  const [visible, set] = useState(false);
  const action = (visible ? "Ocultar" : "Mostrar") + " senha";
  return (
    <span className="password">
      <input
        {...props}
        id={id}
        type={visible ? "text" : "password"}
        aria-label={label}
        autoCapitalize="none"
        spellCheck={false}
      />
      <button
        type="button"
        aria-label={action}
        title={action}
        aria-pressed={visible}
        aria-controls={id}
        onClick={() => set((v) => !v)}
      >
        {visible ? <EyeOff aria-hidden /> : <Eye aria-hidden />}
      </button>
    </span>
  );
}
