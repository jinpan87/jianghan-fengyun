import type { Metadata } from 'next';
import './globals.css';

export const metadata: Metadata = {
  title: '江汉风云',
  description: '江汉争衡 · 大地图旬令策略',
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="zh-CN">
      <body>{children}</body>
    </html>
  );
}
