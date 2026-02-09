'use client';

import Link from 'next/link';
import { usePathname } from 'next/navigation';
import { useEffect, useMemo, useState } from 'react';
import { Moon, Sun } from 'lucide-react';
import { useToast } from '@/components/ui';

type NavLink = {
  href: string;
  label: string;
};

const LINKS: NavLink[] = [
  { href: '/', label: '首页' },
  { href: '/projects', label: '项目' },
  { href: '/subscriptions', label: '订阅' },
  { href: '/apis', label: 'API' },
  { href: '/global-ignore-rules', label: '忽略规则' },
  { href: '/synthetic-monitor', label: '合成探测' },
  { href: '/policies', label: '策略' },
  { href: '/alerts', label: '告警' },
  { href: '/notifications', label: '通知' },
  { href: '/ops', label: '运维' },
  { href: '/settings', label: '设置' }
];

type ThemeMode = 'light' | 'dark';

function applyTheme(mode: ThemeMode) {
  if (typeof document === 'undefined') return;
  document.documentElement.classList.toggle('dark', mode === 'dark');
}

export default function TopNav() {
  const pathname = usePathname() || '/';

  const { push } = useToast();

  const [theme, setTheme] = useState<ThemeMode>('light');

  const activeHref = useMemo(() => {
    const found = LINKS.find((l) => (l.href === '/' ? pathname === '/' : pathname.startsWith(l.href)));
    return found?.href ?? '/';
  }, [pathname]);

  useEffect(() => {
    try {
      const stored = window.localStorage.getItem('theme');
      if (stored === 'light' || stored === 'dark') {
        setTheme(stored);
        applyTheme(stored);
        return;
      }
    } catch {
      // ignore
    }

    const prefersDark = window.matchMedia?.('(prefers-color-scheme: dark)')?.matches ?? false;
    const initial: ThemeMode = prefersDark ? 'dark' : 'light';
    setTheme(initial);
    applyTheme(initial);
  }, []);

  function toggleTheme() {
    const next: ThemeMode = theme === 'dark' ? 'light' : 'dark';
    setTheme(next);
    applyTheme(next);
    try {
      window.localStorage.setItem('theme', next);
    } catch {
      // ignore
    }

    push({
      variant: 'info',
      title: '主题已切换',
      description: next === 'dark' ? '已启用深色模式。' : '已启用浅色模式。'
    });
  }

  return (
    <nav className="nav">
      <div className="navLinks" aria-label="主导航" role="navigation">
        {LINKS.map((l) => {
          const active = l.href === activeHref;
          return (
            <Link key={l.href} href={l.href} className={active ? 'navActive' : undefined}>
              {l.label}
            </Link>
          );
        })}
      </div>
      <div className="navTools">
        <button type="button" className="navIconBtn" onClick={toggleTheme} aria-label={theme === 'dark' ? '切换浅色模式' : '切换深色模式'}>
          {theme === 'dark' ? <Sun size={16} /> : <Moon size={16} />}
        </button>
      </div>
    </nav>
  );
}
