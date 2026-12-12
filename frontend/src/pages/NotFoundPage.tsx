import { ArrowLeft } from 'lucide-react'
import { Link } from 'react-router'

export default function NotFoundPage() {
  return (
    <section className="flex min-h-[60vh] flex-col
      items-center justify-center text-center">

      <span className="text-8xl font-bold text-primary">
        404
      </span>

      <h1 className="mt-4 text-3xl font-semibold">
        Page Not Found
      </h1>

      <p className="mt-3 text-muted">
        The requested page does not exist.
      </p>

      <Link
        to="/"
        className="mt-8 inline-flex items-center gap-2
          rounded-lg bg-primary px-5 py-3
          font-semibold text-background
          hover:bg-primary-hover"
      >
        <ArrowLeft className="size-4" />
        Back to Home
      </Link>
    </section>
  )
}