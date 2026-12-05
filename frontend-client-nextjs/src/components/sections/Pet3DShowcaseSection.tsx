'use client';

import React from 'react';
import Link from 'next/link';
import dynamic from 'next/dynamic';
import { ArrowUpRight, Box } from 'lucide-react';

const PetModelViewer = dynamic(
  () => import('../3d/PetModelViewer').then((mod) => mod.PetModelViewer),
  {
    ssr: false,
    loading: () => (
      <div className="w-full h-[420px] sm:h-[500px] lg:h-[560px] rounded-2xl bg-white/10 animate-pulse flex items-center justify-center text-white/75">
        <span className="text-sm font-medium">Đang khởi tạo không gian 3D...</span>
      </div>
    ),
  }
);

export const Pet3DShowcaseSection: React.FC = () => {
  return (
    <section id="pet-3d-viewer" className="py-10 sm:py-16 px-4 sm:px-6 lg:px-8 max-w-7xl mx-auto scroll-mt-20">
      <div className="rounded-3xl bg-[#1E1B18] text-white p-6 sm:p-10 lg:p-12 shadow-[0_20px_48px_rgba(30,27,24,0.14)]">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 lg:gap-10 items-center">
          {/* Left Intro */}
          <div className="lg:col-span-5 space-y-5">
            <div className="inline-flex items-center gap-2 rounded-full bg-white/10 px-3.5 py-1.5 text-xs font-semibold text-[#F4B69C]">
              <Box className="w-3.5 h-3.5" />
              <span>Tương tác 3D trực tiếp</span>
            </div>

            <h2 className="text-2xl sm:text-4xl font-extrabold tracking-tight text-white leading-tight">
              Ngắm nhìn từng giống thú cưng ở góc độ 360°
            </h2>

            <p className="text-white/75 text-sm leading-relaxed">
              Rê chuột hoặc chạm để xoay mô hình 3D theo thời gian thực, quan sát tỷ lệ vóc dáng giữa các giống chó mèo trước khi đặt đón bé.
            </p>

            {/* Real Value Props (No inflated vanity metrics) */}
            <div className="pt-4 grid grid-cols-3 gap-4 border-t border-white/15">
              <div>
                <div className="text-lg sm:text-xl font-extrabold text-white">360°</div>
                <div className="text-xs text-white/70 mt-0.5">Quan sát trực quan</div>
              </div>
              <div>
                <div className="text-lg sm:text-xl font-extrabold text-white">Tiêm phòng</div>
                <div className="text-xs text-white/70 mt-0.5">Sổ theo dõi rõ ràng</div>
              </div>
              <div>
                <div className="text-lg sm:text-xl font-extrabold text-white">7 ngày</div>
                <div className="text-xs text-white/70 mt-0.5">Bảo hành sức khỏe</div>
              </div>
            </div>

            <div className="pt-2">
              <Link
                href="/studio-3d"
                className="inline-flex items-center justify-center gap-2 min-h-[44px] px-6 py-3 bg-[#C85A32] hover:bg-[#A94724] text-white font-semibold text-sm rounded-full transition-colors"
              >
                <span>Mở toàn màn hình 3D Studio</span>
                <ArrowUpRight className="w-4 h-4" />
              </Link>
            </div>
          </div>

          {/* Right 3D Canvas */}
          <div className="lg:col-span-7">
            <PetModelViewer />
          </div>
        </div>
      </div>
    </section>
  );
};
