'use client';

import React from 'react';
import { ShieldCheck, Stethoscope, Leaf, Box } from 'lucide-react';

const STANDARDS = [
  {
    step: '01',
    icon: ShieldCheck,
    title: 'Sổ tiêm phòng rõ ràng',
    description: 'Mỗi bé thú cưng đều có sổ theo dõi y tế, lịch sử tiêm phòng và nguồn gốc minh bạch.',
  },
  {
    step: '02',
    icon: Stethoscope,
    title: 'Bảo hành sức khỏe 7 ngày',
    description: 'Đồng hành hướng dẫn chăm sóc, dinh dưỡng và theo dõi 1-1 sau khi đón bé về nhà.',
  },
  {
    step: '03',
    icon: Leaf,
    title: 'Thức ăn & phụ kiện sạch',
    description: 'Ưu tiên nguyên liệu hữu cơ, chất liệu bền đẹp và an toàn cho sinh hoạt hằng ngày.',
  },
  {
    step: '04',
    icon: Box,
    title: 'Xem 3D & kiểm tra hàng',
    description: 'Quan sát trực quan 360° trước khi đặt và kiểm tra kỹ hàng hóa trước khi thanh toán.',
  },
];

export const AboutSection: React.FC = () => {
  return (
    <section id="about" className="py-16 sm:py-24 px-4 sm:px-6 lg:px-8 max-w-7xl mx-auto scroll-mt-20">
      <div className="mb-12 sm:mb-16 max-w-2xl">
        <span className="text-xs font-bold uppercase tracking-wider text-[#C85A32] block mb-1.5">
          Tiêu chuẩn tại Pet Zone
        </span>
        <h2 className="text-2xl sm:text-4xl font-extrabold tracking-tight text-[#1E1B18]">
          An tâm từ lúc chọn bé đến khi chăm sóc mỗi ngày
        </h2>
      </div>

      <div className="relative lg:pb-10">
        {/* Subtle Zigzag Connector Path (Desktop) */}
        <svg
          aria-hidden="true"
          viewBox="0 0 1200 160"
          fill="none"
          className="hidden lg:block absolute top-16 left-0 w-full h-40 pointer-events-none z-0 opacity-45"
        >
          <path
            d="M 140 50 Q 290 10, 440 95 T 760 55 T 1060 95"
            stroke="#C85A32"
            strokeWidth="2"
            strokeDasharray="6 8"
            strokeLinecap="round"
          />
        </svg>

        {/* Zigzag Cloud Bubbles Grid */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-x-6 gap-y-10 relative z-10">
          {STANDARDS.map((item, idx) => {
            const Icon = item.icon;
            const isLower = idx % 2 === 1;

            return (
              <div
                key={item.title}
                className={`relative pt-4 transition-transform duration-300 hover:-translate-y-1 ${
                  isLower ? 'sm:translate-y-6 lg:translate-y-10' : ''
                }`}
                style={{
                  filter: 'drop-shadow(0 10px 24px rgba(30, 27, 24, 0.07))',
                }}
              >
                {/* Cloud Bubble Top Puffs */}
                <div aria-hidden="true" className="pointer-events-none">
                  <span className="absolute top-0 left-7 w-14 h-14 rounded-full bg-white" />
                  <span className="absolute -top-2 left-16 w-16 h-16 rounded-full bg-white" />
                  <span className="absolute top-1 right-8 w-12 h-12 rounded-full bg-white" />
                </div>

                {/* Main Cloud Body */}
                <div className="relative bg-white rounded-[2.25rem] p-6 pt-5 flex flex-col gap-4 h-full">
                  <div className="flex items-center justify-between gap-2">
                    <div className="w-11 h-11 rounded-2xl bg-[#2F6B4F]/10 text-[#2F6B4F] flex items-center justify-center shrink-0">
                      <Icon className="w-5 h-5" />
                    </div>
                    <span className="text-xs font-extrabold text-[#C85A32] bg-[#F8F5F0] px-3 py-1 rounded-full">
                      {item.step}
                    </span>
                  </div>

                  <div className="space-y-1.5">
                    <h3 className="text-[15px] font-bold text-[#1E1B18] leading-snug whitespace-nowrap truncate">
                      {item.title}
                    </h3>
                    <p className="text-sm text-[#5C5650] leading-relaxed">
                      {item.description}
                    </p>
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      </div>
    </section>
  );
};
