import type { Metadata } from 'next';
import { Be_Vietnam_Pro, Plus_Jakarta_Sans } from 'next/font/google';
import './globals.css';
import { CartProvider } from '@/context/CartContext';
import { AuthProvider } from '@/components/providers/AuthProvider';
import { ApiStatusProvider } from '@/components/providers/ApiStatusProvider';
import { FallbackBanner } from '@/components/ui/FallbackBanner';
import { CartDrawer } from '@/components/ui/CartDrawer';
import { QuickViewModal } from '@/components/ui/QuickViewModal';
import { ToastNotification } from '@/components/ui/ToastNotification';

const beVietnamPro = Be_Vietnam_Pro({
  subsets: ['vietnamese', 'latin'],
  weight: ['400', '500', '600', '700'],
  variable: '--font-be-vietnam',
  display: 'swap',
});

const plusJakarta = Plus_Jakarta_Sans({
  subsets: ['vietnamese', 'latin'],
  weight: ['600', '700', '800'],
  variable: '--font-plus-jakarta',
  display: 'swap',
});

export const metadata: Metadata = {
  title: 'Pet Zone',
  description:
    'Nền tảng thương mại điện tử chuyên cung cấp thức ăn hữu cơ sấy lạnh, bát gốm sứ công thái học 3D và phụ kiện cao cấp cho thú cưng hiện đại.',
  keywords: [
    'pet zone',
    'đồ thú cưng',
    'thức ăn chó mèo hữu cơ',
    'bát gốm 3D',
    'vòng cổ airtag',
    'phụ kiện thú cưng',
  ],
};

export default function RootLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return (
    <html lang="vi" data-scroll-behavior="smooth" className={`${beVietnamPro.variable} ${plusJakarta.variable}`}>
      <body className="min-h-screen bg-[#F8F5F0] text-[#1E1B18] font-sans antialiased selection:bg-[#C85A32] selection:text-white">
        <ApiStatusProvider>
          <FallbackBanner />
          <AuthProvider>
            <CartProvider>
              <CartDrawer />
              <QuickViewModal />
              <ToastNotification />
              {children}
            </CartProvider>
          </AuthProvider>
        </ApiStatusProvider>
      </body>
    </html>
  );
}
