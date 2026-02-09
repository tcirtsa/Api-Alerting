'use client';

import React from 'react';

interface StackProps extends React.HTMLAttributes<HTMLDivElement> {
  children: React.ReactNode;
}

export const Stack = React.forwardRef<HTMLDivElement, StackProps>(
  ({ className = '', ...props }, ref) => {
    const classes = `stack ${className}`.trim();
    return <div ref={ref} className={classes} {...props} />;
  }
);

Stack.displayName = 'Stack';

interface GridProps extends React.HTMLAttributes<HTMLDivElement> {
  children: React.ReactNode;
}

export const Grid = React.forwardRef<HTMLDivElement, GridProps>(
  ({ className = '', ...props }, ref) => {
    const classes = `grid ${className}`.trim();
    return <div ref={ref} className={classes} {...props} />;
  }
);

Grid.displayName = 'Grid';

interface FormGridProps extends React.HTMLAttributes<HTMLDivElement> {
  children: React.ReactNode;
}

export const FormGrid = React.forwardRef<HTMLDivElement, FormGridProps>(
  ({ className = '', ...props }, ref) => {
    const classes = `formGrid ${className}`.trim();
    return <div ref={ref} className={classes} {...props} />;
  }
);

FormGrid.displayName = 'FormGrid';

interface PageHeaderProps extends React.HTMLAttributes<HTMLDivElement> {
  title?: string;
  subtitle?: string;
  actions?: React.ReactNode;
  children?: React.ReactNode;
}

export const PageHeader = React.forwardRef<HTMLDivElement, PageHeaderProps>(
  ({ title, subtitle, actions, className = '', children, ...props }, ref) => {
    const classes = `pageHeader ${className}`.trim();
    return (
      <div ref={ref} className={classes} {...props}>
        {children ? (
          children
        ) : (
          <>
            <div>
              {title && <div style={{ fontWeight: 800, fontSize: 16 }}>{title}</div>}
              {subtitle && <div className="muted" style={{ marginTop: 6 }}>{subtitle}</div>}
            </div>
            {actions && <div className="actions">{actions}</div>}
          </>
        )}
      </div>
    );
  }
);

PageHeader.displayName = 'PageHeader';

interface ContainerProps extends React.HTMLAttributes<HTMLDivElement> {
  children: React.ReactNode;
}

export const Container = React.forwardRef<HTMLDivElement, ContainerProps>(
  ({ className = '', ...props }, ref) => {
    const classes = `container ${className}`.trim();
    return <div ref={ref} className={classes} {...props} />;
  }
);

Container.displayName = 'Container';
