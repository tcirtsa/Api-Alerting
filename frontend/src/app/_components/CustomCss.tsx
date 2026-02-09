'use client';

import { useEffect, useState } from 'react';
import { fetchSettingsSnapshot } from '@/lib/settings';

const CUSTOM_CSS_EVENT = 'custom-css-update';

export function emitCustomCssUpdate(css: string) {
  if (typeof window === 'undefined') return;
  window.dispatchEvent(new CustomEvent<string>(CUSTOM_CSS_EVENT, { detail: css }));
}

export default function CustomCss() {
  const [css, setCss] = useState('');

  useEffect(() => {
    let active = true;
    fetchSettingsSnapshot()
      .then((data) => {
        if (!active) return;
        setCss(data.customCss || '');
      })
      .catch(() => {
        if (!active) return;
        setCss('');
      });

    return () => {
      active = false;
    };
  }, []);

  useEffect(() => {
    function handle(event: Event) {
      const detail = (event as CustomEvent<string>).detail;
      if (typeof detail === 'string') {
        setCss(detail);
      }
    }

    window.addEventListener(CUSTOM_CSS_EVENT, handle);
    return () => window.removeEventListener(CUSTOM_CSS_EVENT, handle);
  }, []);

  if (!css || css.trim() === '') {
    return null;
  }

  return <style data-app-custom-css>{css}</style>;
}
