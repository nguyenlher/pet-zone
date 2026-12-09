'use client';

import React, { useState } from 'react';
import { ArrowRight, Check } from 'lucide-react';

export const NewsletterSection: React.FC = () => {
  const [email, setEmail] = useState('');
  const [isSubscribed, setIsSubscribed] = useState(false);

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!email || !email.includes('@')) return;
    setIsSubscribed(true);
  };

  return (
    <section className="py-10 sm:py-14 px-4 sm:px-6 lg:px-8 max-w-7xl mx-auto">
      <div className="rounded-3xl bg-[#EFEAE2] border border-[#1E1B18]/10 p-6 sm:p-10 lg:p-12">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-center">
          <div className="lg:col-span-6 space-y-2">
            <span className="text-xs font-bold uppercase tracking-wider text-[#C85A32] block">
              Bản tin chăm sóc thú cưng
            </span>
            <h2 className="text-2xl sm:text-3xl font-extrabold tracking-tight text-[#1E1B18]">
              Nhận ưu đãi 15% cho đơn đầu tiên
            </h2>
            <p className="text-sm text-[#5C5650] leading-relaxed">
              Cập nhật lịch tiêm phòng tham khảo, hướng dẫn dinh dưỡng và mã giảm giá dành riêng cho thành viên.
            </p>
          </div>

          <div className="lg:col-span-6">
            {!isSubscribed ? (
              <form
                onSubmit={handleSubmit}
                className="flex flex-col sm:flex-row items-stretch sm:items-center gap-2.5"
              >
                <input
                  type="email"
                  required
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="Nhập email của bạn..."
                  aria-label="Địa chỉ email nhận ưu đãi"
                  className="w-full sm:flex-1 min-h-[44px] px-5 py-3 bg-white border border-[#1E1B18]/15 text-[#1E1B18] placeholder:text-[#5C5650]/60 text-sm focus:outline-none focus:border-[#C85A32] rounded-full transition-colors"
                />
                <button
                  type="submit"
                  className="min-h-[44px] px-6 py-3 bg-[#C85A32] hover:bg-[#A94724] text-white font-semibold text-sm shrink-0 transition-colors rounded-full cursor-pointer flex items-center justify-center gap-1.5 shadow-sm"
                >
                  <span>Đăng ký</span>
                  <ArrowRight className="w-4 h-4" />
                </button>
              </form>
            ) : (
              <div className="p-4 border border-[#2F6B4F]/25 bg-white space-y-1.5 rounded-2xl shadow-sm">
                <div className="flex items-center gap-2 text-[#2F6B4F] font-bold text-sm">
                  <Check className="w-4 h-4" />
                  <span>Đăng ký thành công</span>
                </div>
                <p className="text-sm text-[#5C5650]">
                  Mã giảm giá <strong className="text-[#1E1B18] font-mono bg-[#EFEAE2] px-2 py-0.5 rounded-full">PETZONE15</strong> đã sẵn sàng cho email{' '}
                  <span className="text-[#1E1B18] font-medium">{email}</span>.
                </p>
              </div>
            )}
            <p className="text-xs text-[#5C5650] mt-2.5">
              Bạn có thể hủy nhận tin bất kỳ lúc nào.
            </p>
          </div>
        </div>
      </div>
    </section>
  );
};
