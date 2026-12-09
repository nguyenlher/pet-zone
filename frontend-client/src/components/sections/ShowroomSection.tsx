'use client';

import React from 'react';
import Link from 'next/link';
import { ArrowRight, Compass, Layers, Laptop, PawPrint } from 'lucide-react';

export const ShowroomSection: React.FC = () => {
  return (
    <section id="showroom" className="py-16 sm:py-20 px-4 sm:px-6 lg:px-8 max-w-7xl mx-auto">
      <div className="relative rounded-3xl overflow-hidden bg-gradient-to-br from-[#F7B9C9]/25 via-[#FBF9FA] to-[#CFE0C8]/30 text-[#1D1F24] p-8 sm:p-12 lg:p-14 border border-[#111834]/5 shadow-[0_14px_40px_rgba(17,24,52,0.05)]">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 lg:gap-12 items-center">
          {/* Left Column: Heading & Description */}
          <div className="lg:col-span-7 space-y-6">
            <div className="inline-flex items-center gap-2 rounded-full bg-white px-3.5 py-1.5 text-xs font-semibold text-[#E58A94] shadow-sm">
              <PawPrint className="w-3.5 h-3.5 fill-[#E58A94]" />
              <span>3D Interactive Canvas</span>
            </div>

            <h2 className="text-3xl sm:text-4xl lg:text-5xl font-extrabold tracking-tight text-[#1D1F24] leading-tight">
              Trải nghiệm 3D Studio sống động
            </h2>

            <p className="text-[#5B5E66] text-xs sm:text-sm leading-relaxed max-w-xl">
              Quan sát đa chiều với công nghệ Unity WebGL. Xoay 360 độ, ngắm nhìn từng chi tiết lông, màu sắc và tỷ lệ thực của thú cưng từ mọi góc độ.
            </p>

            {/* Quick Feature Badges */}
            <div className="flex flex-wrap items-center gap-2.5 pt-1">
              <span className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-full bg-white/85 border border-[#111834]/5 text-xs font-medium text-[#111834] shadow-sm">
                <Compass className="w-3.5 h-3.5 text-[#E58A94]" />
                Xoay 360° Realtime
              </span>
              <span className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-full bg-white/85 border border-[#111834]/5 text-xs font-medium text-[#111834] shadow-sm">
                <Layers className="w-3.5 h-3.5 text-[#E58A94]" />
                Tỷ lệ mô phỏng chuẩn
              </span>
              <span className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-full bg-white/85 border border-[#111834]/5 text-xs font-medium text-[#111834] shadow-sm">
                <Laptop className="w-3.5 h-3.5 text-[#E58A94]" />
                Unity WebGL
              </span>
            </div>

            <div className="pt-2">
              <Link
                href="/studio-3d"
                className="inline-flex items-center gap-2.5 px-7 py-3.5 bg-[#111834] text-white hover:bg-[#1c264f] text-xs sm:text-sm font-semibold transition-all rounded-full cursor-pointer shadow-md hover:shadow-lg"
              >
                <span>Khám phá 3D Studio</span>
                <ArrowRight className="w-4 h-4" />
              </Link>
            </div>
          </div>

          {/* Right Column: Visual Teaser Card */}
          <div className="lg:col-span-5">
            <div className="relative rounded-3xl bg-white border border-[#111834]/5 p-6 sm:p-7 shadow-[0_16px_40px_rgba(17,24,52,0.08)]">
              <div className="flex items-center justify-between pb-3 border-b border-[#111834]/5 mb-5 text-xs font-medium text-[#6B6E78]">
                <span>Viewport Controller</span>
                <span className="px-2.5 py-0.5 rounded-full bg-[#EAE2E4]/70 text-[#111834] text-[11px] font-semibold">
                  WebGL 0.1.0
                </span>
              </div>

              <div className="aspect-video w-full rounded-2xl bg-gradient-to-br from-[#EAE2E4]/70 to-[#CED8E6]/60 flex flex-col items-center justify-center p-6 text-center">
                <p className="text-sm font-bold text-[#111834] mb-1">Không gian mô hình 3D</p>
                <p className="text-xs text-[#5B5E66]">Tương tác trực tiếp ngay trên trình duyệt</p>
              </div>

              <div className="mt-4 flex items-center justify-between text-xs text-[#6B6E78]">
                <span>Chế độ: Standalone</span>
                <span className="px-3 py-1 rounded-full bg-[#E58A94]/15 text-[#D06270] font-semibold">
                  Sẵn sàng trải nghiệm
                </span>
              </div>
            </div>
          </div>
        </div>
      </div>
    </section>
  );
};
