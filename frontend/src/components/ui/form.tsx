'use client';

import React from 'react';

interface FormFieldProps extends React.HTMLAttributes<HTMLDivElement> {
  label?: string;
  error?: string;
  hint?: string;
  children: React.ReactNode;
}

export const FormField = React.forwardRef<HTMLDivElement, FormFieldProps>(
  ({ label, error, hint, className = '', children, ...props }, ref) => {
    return (
      <div ref={ref} className={`formField ${className}`.trim()} {...props}>
        {label && <label className="formLabel">{label}</label>}
        {children}
        {hint && !error && <div className="inlineHint">{hint}</div>}
        {error && <div className="formError">{error}</div>}
      </div>
    );
  }
);

FormField.displayName = 'FormField';

interface InputProps extends React.InputHTMLAttributes<HTMLInputElement> {
  label?: string;
  error?: string;
  hint?: string;
}

export const Input = React.forwardRef<HTMLInputElement, InputProps>(
  ({ label, error, hint, className = '', ...props }, ref) => {
    if (label || error || hint) {
      return (
        <FormField label={label} error={error} hint={hint}>
          <input ref={ref} className={className} {...props} />
        </FormField>
      );
    }
    return <input ref={ref} className={className} {...props} />;
  }
);

Input.displayName = 'Input';

interface SelectProps extends React.SelectHTMLAttributes<HTMLSelectElement> {
  label?: string;
  error?: string;
  hint?: string;
  options?: Array<{ value: string; label: string }>;
  children?: React.ReactNode;
}

export const Select = React.forwardRef<HTMLSelectElement, SelectProps>(
  ({ label, error, hint, options, className = '', children, ...props }, ref) => {
    const content = options ? (
      <>
        {options.map((opt) => (
          <option key={opt.value} value={opt.value}>
            {opt.label}
          </option>
        ))}
      </>
    ) : (
      children
    );

    if (label || error || hint) {
      return (
        <FormField label={label} error={error} hint={hint}>
          <select ref={ref} className={className} {...props}>
            {content}
          </select>
        </FormField>
      );
    }
    return (
      <select ref={ref} className={className} {...props}>
        {content}
      </select>
    );
  }
);

Select.displayName = 'Select';

interface TextAreaProps extends React.TextareaHTMLAttributes<HTMLTextAreaElement> {
  label?: string;
  error?: string;
  hint?: string;
}

export const TextArea = React.forwardRef<HTMLTextAreaElement, TextAreaProps>(
  ({ label, error, hint, className = '', ...props }, ref) => {
    if (label || error || hint) {
      return (
        <FormField label={label} error={error} hint={hint}>
          <textarea ref={ref} className={className} {...props} />
        </FormField>
      );
    }
    return <textarea ref={ref} className={className} {...props} />;
  }
);

TextArea.displayName = 'TextArea';

interface CheckboxProps extends React.InputHTMLAttributes<HTMLInputElement> {
  label?: string;
}

export const Checkbox = React.forwardRef<HTMLInputElement, CheckboxProps>(
  ({ label, className = '', ...props }, ref) => {
    return (
      <label style={{ display: 'flex', gap: 8, alignItems: 'center' }}>
        <input ref={ref} type="checkbox" className={className} {...props} />
        {label && <span className="muted">{label}</span>}
      </label>
    );
  }
);

Checkbox.displayName = 'Checkbox';
