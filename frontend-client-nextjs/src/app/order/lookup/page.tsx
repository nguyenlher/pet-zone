import React from 'react';
import { Metadata } from 'next';
import Link from 'next/link';
import { Package, ShieldCheck, Headphones, RotateCcw, ChevronRight, User } from 'lucide-react';
import OrderLookupForm from '@/components/order/OrderLookupForm';

export const metadata: Metadata = {
  title: 'Tra cứu đơn hàng | Pet Zone 3D',
  description: 'Theo dõi hành trình xử lý và vận chuyển đơn hàng nhanh chóng bằng Mã đơn hàng và Số điện thoại nhận hàng tại Pet Zone 3D.',
};

export default function OrderLookupPage() {
  return (
    <main className="min-h-screen bg-[#FBF9FA] text-[#1D1F24] pt-24 md:pt-28 pb-24 px-4 sm:px-6 lg:px-8 relative">
      <div className="max-w-xl mx-auto">
        {/* Breadcrumb */}
        <div className="flex items-center justify-center gap-2 text-xs text-[#6B6E78] mb-6">
          <Link href="/" className="hover:text-[#111834] transition-colors">
            Trang chủ
          </Link>
          <ChevronRight className="w-3.5 h-3.5" />
          <span className="text-[#111834] font-semibold">Tra cứu đơn hàng</span>
        </div>

        {/* Hero title */}
        <div className="text-center mb-8">
          <span className="text-xs font-semibold text-[#E58A94] block mb-1.5">
            Theo dõi vận chuyển
          </span>
          <h1 className="text-2xl sm:text-3xl md:text-4xl font-extrabold text-[#111834] tracking-tight mb-2">
            Tra cứu đơn hàng
          </h1>
          <p className="text-[#5B5E66] text-xs sm:text-sm max-w-md mx-auto leading-relaxed">
            Dành cho khách hàng chưa đăng nhập. Nhập mã đơn và số điện thoại nhận hàng để kiểm tra tiến trình chuẩn bị và vận chuyển.
          </p>
        </div>

        {/* Form Container Card */}
        <div className="bg-white rounded-3xl border border-[#111834]/5 shadow-[0_14px_40px_rgba(17,24,52,0.06)] p-6 sm:p-8 relative">
          <OrderLookupForm />
        </div>

        {/* Help and Support Grid */}
        <div className="mt-8 grid grid-cols-1 sm:grid-cols-3 gap-3 text-center">
          {/* Account link */}
          <Link
            href="/account/orders"
            className="p-4 rounded-2xl bg-white border border-[#111834]/5 shadow-sm hover:shadow-md transition-all flex flex-col items-center gap-2 group cursor-pointer"
          >
            <div className="w-9 h-9 rounded-full bg-[#FDF2F4] group-hover:bg-[#111834] group-hover:text-white transition-colors flex items-center justify-center text-[#E58A94]">
              <User className="w-4 h-4" />
            </div>
            <div>
              <span className="block text-xs font-bold text-[#1D1F24]">Đã có tài khoản?</span>
              <span className="text-[11px] text-[#6B6E78]">Xem lịch sử đơn</span>
            </div>
          </Link>

          {/* Hotline */}
          <div className="p-4 rounded-2xl bg-white border border-[#111834]/5 shadow-sm flex flex-col items-center gap-2">
            <div className="w-9 h-9 rounded-full bg-[#EDF2F8] flex items-center justify-center text-[#111834]">
              <Headphones className="w-4 h-4" />
            </div>
            <div>
              <span className="block text-xs font-bold text-[#1D1F24]">Hotline hỗ trợ</span>
              <span className="text-[11px] text-[#5B5E66] font-semibold font-mono">1900 6868</span>
            </div>
          </div>

          {/* Policy */}
          <div className="p-4 rounded-2xl bg-white border border-[#111834]/5 shadow-sm flex flex-col items-center gap-2">
            <div className="w-9 h-9 rounded-full bg-[#EEF4EC] flex items-center justify-center text-[#4C7A58]">
              <RotateCcw className="w-4 h-4" />
            </div>
            <div>
              <span className="block text-xs font-bold text-[#1D1F24]">Chính sách</span>
              <span className="text-[11px] text-[#6B6E78]">Đổi trả 7 ngày</span>
            </div>
          </div>
        </div>
      </div>
    </main>
  );
}
