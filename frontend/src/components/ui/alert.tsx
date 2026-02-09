import * as React from "react"
import { cva, type VariantProps } from "class-variance-authority"

import { cn } from "@/lib/utils"

const alertVariants = cva(
  "relative w-full rounded-lg border p-4 [&>svg~*]:pl-7 [&>svg+div]:translate-y-[-3px] [&>svg]:absolute [&>svg]:left-4 [&>svg]:top-4 [&>svg]:text-foreground",
  {
    variants: {
      variant: {
        error:
          "border-destructive/50 text-destructive dark:border-destructive [&>svg]:text-destructive",
        warning: "border-amber-500/40 text-amber-800 dark:text-amber-200 [&>svg]:text-amber-500",
        success: "border-emerald-500/40 text-emerald-800 dark:text-emerald-200 [&>svg]:text-emerald-500",
        info: "border-sky-500/40 text-sky-800 dark:text-sky-200 [&>svg]:text-sky-500",
        default: "bg-background text-foreground",
        destructive:
          "border-destructive/50 text-destructive dark:border-destructive [&>svg]:text-destructive",
      },
    },
    defaultVariants: {
      variant: "default",
    },
  }
)

export interface AlertProps
  extends React.HTMLAttributes<HTMLDivElement>,
    VariantProps<typeof alertVariants> {
  message?: string | null
  onDismiss?: () => void
}

const Alert = React.forwardRef<
  HTMLDivElement,
  AlertProps
>(({ className, variant, message, onDismiss, children, ...props }, ref) => {
  if (!message && !children) return null

  return (
    <div
      ref={ref}
      role="alert"
      className={cn(alertVariants({ variant }), className)}
      {...props}
    >
      <div className="flex items-start justify-between gap-4">
        <div className="text-sm leading-relaxed">{children ?? message}</div>
        {onDismiss ? (
          <button
            type="button"
            className="text-muted-foreground hover:text-foreground"
            onClick={onDismiss}
            aria-label="dismiss"
          >
            ×
          </button>
        ) : null}
      </div>
    </div>
  )
})
Alert.displayName = "Alert"

const AlertTitle = React.forwardRef<
  HTMLParagraphElement,
  React.HTMLAttributes<HTMLHeadingElement>
>(({ className, ...props }, ref) => (
  <h5
    ref={ref}
    className={cn("mb-1 font-medium leading-none tracking-tight", className)}
    {...props}
  />
))
AlertTitle.displayName = "AlertTitle"

const AlertDescription = React.forwardRef<
  HTMLParagraphElement,
  React.HTMLAttributes<HTMLParagraphElement>
>(({ className, ...props }, ref) => (
  <div
    ref={ref}
    className={cn("text-sm [&_p]:leading-relaxed", className)}
    {...props}
  />
))
AlertDescription.displayName = "AlertDescription"

export { Alert, AlertTitle, AlertDescription }
