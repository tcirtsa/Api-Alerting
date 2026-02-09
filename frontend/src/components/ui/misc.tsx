'use client';

import React from 'react';

interface TextProps extends React.HTMLAttributes<HTMLDivElement> {
  variant?: 'default' | 'muted' | 'code';
  children: React.ReactNode;
}

export const Text = React.forwardRef<HTMLDivElement, TextProps>(
  ({ variant = 'default', className = '', ...props }, ref) => {
    const classes = variant === 'muted' ? `muted ${className}` : variant === 'code' ? `code ${className}` : className;
    return <div ref={ref} className={classes.trim()} {...props} />;
  }
);

Text.displayName = 'Text';

interface CodeBlockProps extends React.HTMLAttributes<HTMLDivElement> {
  clamp?: boolean;
  children: string;
}

export const CodeBlock = React.forwardRef<HTMLDivElement, CodeBlockProps>(
  ({ clamp = false, className = '', children, ...props }, ref) => {
    const classes = `code ${clamp ? 'codeClamp' : ''} ${className}`.trim();
    return (
      <div ref={ref} className={classes} {...props}>
        <pre>{children}</pre>
      </div>
    );
  }
);

CodeBlock.displayName = 'CodeBlock';

interface DetailsBoxProps extends React.HTMLAttributes<HTMLDetailsElement> {
  summary: string;
  children: React.ReactNode;
}

export const DetailsBox = React.forwardRef<HTMLDetailsElement, DetailsBoxProps>(
  ({ summary, className = '', children, ...props }, ref) => {
    const classes = `detailsBox ${className}`.trim();
    return (
      <details ref={ref} className={classes} {...props}>
        <summary>{summary}</summary>
        {children}
      </details>
    );
  }
);

DetailsBox.displayName = 'DetailsBox';

interface LoadingProps {
  message?: string;
}

export const Loading = ({ message = 'Loading...' }: LoadingProps) => {
  return <div className="muted">{message}</div>;
};

interface EmptyStateProps {
  title: string;
  description?: string;
  action?: React.ReactNode;
}

export const EmptyState = ({ title, description, action }: EmptyStateProps) => {
  return (
    <div style={{ textAlign: 'center', padding: '40px 20px' }}>
      <div style={{ fontWeight: 800, fontSize: 16, marginBottom: 8 }}>{title}</div>
      {description && <div className="muted" style={{ marginBottom: 16 }}>{description}</div>}
      {action && <div>{action}</div>}
    </div>
  );
};

interface SeparatorProps extends React.HTMLAttributes<HTMLHRElement> {}

export const Separator = React.forwardRef<HTMLHRElement, SeparatorProps>(
  ({ className = '', ...props }, ref) => {
    return (
      <hr
        ref={ref}
        className={className}
        style={{ border: 'none', borderTop: '1px solid var(--border)', margin: '12px 0', ...props.style }}
        {...props}
      />
    );
  }
);

Separator.displayName = 'Separator';
