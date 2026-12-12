import type { LucideIcon } from 'lucide-react'

interface PagePlaceholderProps {
  title: string
  description: string
  icon: LucideIcon
}

export default function PagePlaceholder({
  title,
  description,
  icon: Icon,
}: PagePlaceholderProps) {
  return (
    <section>
      <div className="mb-8">
        <h1 className="text-3xl font-bold tracking-tight">
          {title}
        </h1>

        <p className="mt-2 text-muted">
          {description}
        </p>
      </div>

      <div className="flex min-h-80 flex-col items-center
        justify-center rounded-xl border border-border
        bg-surface p-8 text-center">

        <div className="mb-5 flex size-16 items-center
          justify-center rounded-2xl bg-primary/10">
          <Icon className="size-8 text-primary" />
        </div>

        <h2 className="text-xl font-semibold">
          {title}
        </h2>

        <p className="mt-2 text-sm text-muted">
          This feature is under development.
        </p>
      </div>
    </section>
  )
}