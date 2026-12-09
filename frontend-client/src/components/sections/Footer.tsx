'use client';

import React from 'react';
import Link from 'next/link';
import { ArrowUp, PawPrint } from 'lucide-react';

export const Footer: React.FC = () => {
  const scrollToTop = () => {
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };

  return (
    <footer className="bg-[#1E1B18] text-white/80 text-sm mt-8">
      <div className="max-w-7xl mx-auto pt-14 pb-10 px-4 sm:px-6 lg:px-8">
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-5 gap-10 pb-12 border-b border-white/15">
          {/* Brand Column + Contact */}
          <div className="lg:col-span-2 space-y-4">
            <Link href="/" className="inline-flex items-center gap-2.5 select-none">
              <div className="w-8 h-8 rounded-full bg-[#C85A32]/20 flex items-center justify-center text-[#F4B69C]">
                <PawPrint className="w-4 h-4 fill-[#F4B69C]" />
              </div>
              <span className="font-extrabold text-xl tracking-tight text-white">
                Pet Zone
              </span>
            </Link>

            <div className="space-y-1.5 text-xs text-white/70">
              <p className="font-bold text-white text-sm">Showroom &amp; Tư vấn</p>
              <p>123 Đường Nguyễn Huệ, Phường Bến Nghé, Quận 1, TP. Hồ Chí Minh</p>
              <p>
                Điện thoại:{' '}
                <a href="tel:0907318993" className="text-white hover:text-[#F4B69C] font-semibold">
                  0907318993
                </a>
                {' · '}
                Email:{' '}
                <a href="mailto:nguyenlher@gmail.com" className="text-white hover:text-[#F4B69C] font-semibold">
                  nguyenlher@gmail.com
                </a>
              </p>
              <p>Thứ Hai – Chủ Nhật: 08:30 – 21:30</p>
            </div>
          </div>

          {/* Links 1: Danh Mục */}
          <div className="space-y-3">
            <h4 className="font-bold text-white text-sm">Danh mục</h4>
            <ul className="space-y-2.5 text-xs text-white/70">
              <li><Link href="/category/thu-cung" className="hover:text-[#F4B69C] transition-colors">Thú cưng thuần chủng</Link></li>
              <li><Link href="/category/thuc-an" className="hover:text-[#F4B69C] transition-colors">Thức ăn &amp; Dinh dưỡng</Link></li>
              <li><Link href="/category/quan-ao" className="hover:text-[#F4B69C] transition-colors">Quần áo &amp; Thời trang</Link></li>
              <li><Link href="/category/nha-chuong" className="hover:text-[#F4B69C] transition-colors">Nhà &amp; Chuồng thú cưng</Link></li>
              <li><Link href="/category/phu-kien" className="hover:text-[#F4B69C] transition-colors">Phụ kiện &amp; Đồ dùng</Link></li>
            </ul>
          </div>

          {/* Links 2: Hỗ trợ khách hàng */}
          <div className="space-y-3">
            <h4 className="font-bold text-white text-sm">Hỗ trợ</h4>
            <ul className="space-y-2.5 text-xs text-white/70">
              <li><Link href="/order/lookup" className="hover:text-[#F4B69C] transition-colors">Tra cứu đơn hàng</Link></li>
              <li><Link href="/checkout" className="hover:text-[#F4B69C] transition-colors">Thanh toán &amp; Giao hàng</Link></li>
              <li><Link href="/#about" className="hover:text-[#F4B69C] transition-colors">Bảo hành sức khỏe 7 ngày</Link></li>
              <li><Link href="/#contact" className="hover:text-[#F4B69C] transition-colors">Liên hệ tư vấn</Link></li>
            </ul>
          </div>

          {/* Links 3: Khám phá */}
          <div className="space-y-3">
            <h4 className="font-bold text-white text-sm">Trải nghiệm</h4>
            <ul className="space-y-2.5 text-xs text-white/70">
              <li><Link href="/studio-3d" className="hover:text-[#F4B69C] transition-colors">3D Studio Experience</Link></li>
              <li><Link href="/#products" className="hover:text-[#F4B69C] transition-colors">Sản phẩm bán chạy</Link></li>
              <li><Link href="/auth/signin" className="hover:text-[#F4B69C] transition-colors">Tài khoản thành viên</Link></li>
            </ul>
          </div>
        </div>

        {/* Bottom Bar */}
        <div className="pt-8 flex flex-col sm:flex-row items-center justify-between gap-4 text-xs text-white/60">
          <p>© {new Date().getFullYear()} Pet Zone. Bảo lưu mọi quyền.</p>

          <button
            type="button"
            onClick={scrollToTop}
            className="inline-flex items-center gap-1.5 min-h-[44px] px-4 py-2 rounded-full bg-white/10 hover:bg-white/20 text-white font-semibold transition-colors cursor-pointer"
          >
            <span>Về đầu trang</span>
            <ArrowUp className="w-3.5 h-3.5" />
          </button>
        </div>
      </div>
    </footer>
  );
};
