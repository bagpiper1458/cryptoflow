import {
  ShieldCheck,
  ArrowRight,
  LockKeyhole,
  History,
  BarChart3,
} from 'lucide-react'

import { Link } from 'react-router'

import BackendStatus from '../components/BackendStatus'

import { useAuth } from '../hooks/useAuth'

const features = [
  {
    icon: LockKeyhole,
    title: 'Authenticated Encryption',
    description:
      'Encrypt and decrypt data using JCA-based AES-128-GCM.',
  },
  {
    icon: History,
    title: 'Operation History',
    description:
      'Manage and review your personal cryptographic operations.',
  },
  {
    icon: BarChart3,
    title: 'Performance Analysis',
    description:
      'Explore experimental Dynamic Multiplication benchmark results.',
  },
]

export default function HomePage() {
    const { isAuthenticated } = useAuth();
  return (
    <section>
      <div className="py-16 text-center sm:py-24">
        <div className="mx-auto mb-6 flex size-20
          items-center justify-center rounded-2xl
          border border-border bg-surface">
          <ShieldCheck className="size-10 text-primary" />
        </div>

        <span className="text-xs font-semibold
          tracking-[0.3em] text-primary">
          CRYPTOGRAPHIC PLATFORM
        </span>

        <h1 className="my-5 text-5xl font-bold
          tracking-tight sm:text-7xl">
          CryptoFlow
        </h1>

        <p className="mx-auto max-w-xl text-lg
          leading-relaxed text-muted">
          Authenticated encryption, personal operation history,
          and cryptographic performance analysis.
        </p>

        <BackendStatus />

        <div className="mt-8 flex flex-wrap
          justify-center gap-4">

          <Link
            to={isAuthenticated ? '/dashboard' : '/register'}
            className="inline-flex items-center gap-2
                rounded-lg bg-primary px-6 py-3 font-semibold
                text-background hover:bg-primary-hover"
            >
            {isAuthenticated ? 'Go to Dashboard' : 'Get Started'}

            <ArrowRight className="size-4" />
        </Link>

          <Link
            to="/benchmarks"
            className="rounded-lg border border-border
              px-6 py-3 font-medium hover:bg-surface"
          >
            View Benchmarks
          </Link>
        </div>
      </div>

      <div className="grid gap-5 md:grid-cols-3">
        {features.map(({ icon: Icon, title, description }) => (
          <article
            key={title}
            className="rounded-xl border border-border
              bg-surface p-6"
          >
            <Icon className="mb-4 size-7 text-primary" />

            <h2 className="text-lg font-semibold">
              {title}
            </h2>

            <p className="mt-2 text-sm leading-relaxed
              text-muted">
              {description}
            </p>
          </article>
        ))}
      </div>
    </section>
  )
}