import type { Metadata } from 'next';
import type { ReactNode } from 'react';
import './globals.css';
import CustomCss from './_components/CustomCss';
import TopNav from './_components/TopNav';
import { ToastProvider, Toaster } from '@/components/ui';

export const metadata: Metadata = {
  title: 'API 预警系统',
  description: '订阅驱动 + 自动策略的企业 API 预警系统'
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="zh-CN">
      <body>
        <ToastProvider>
          <CustomCss />
          <Toaster />
          <div className="topbar">
            <div className="container">
              <header className="header">
                <div>
                  <div style={{ fontSize: 20, fontWeight: 800 }}>API 预警系统</div>
                  <div className="muted" style={{ fontSize: 12, marginTop: 2 }}>
                    订阅驱动 · 自动发现 · 自动策略
                  </div>
                </div>
                <TopNav />
              </header>
            </div>
          </div>
          <div className="container">{children}</div>
        </ToastProvider>
      </body>
    </html>
  );
}
