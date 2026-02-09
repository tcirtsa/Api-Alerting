'use client';

import * as React from 'react';

import { cn } from '@/lib/utils';

type SpinnerProps = React.HTMLAttributes<HTMLDivElement>;

export function Spinner({ className, ...props }: SpinnerProps) {
  return (
    <div
      className={cn(
        'inline-block h-4 w-4 animate-spin rounded-full border-2 border-muted-foreground/30 border-t-muted-foreground',
        className
      )}
      {...props}
    />
  );
}
