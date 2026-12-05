'use client';

import React from 'react';
import Link from 'next/link';
import { ArrowUpRight, Play } from 'lucide-react';

export const HeroSection: React.FC = () => {
  return (
    <section className="relative bg-[#EAE2E4] min-h-[100dvh] flex flex-col justify-between pt-20 sm:pt-24 overflow-hidden">
      <div className="px-4 sm:px-6 lg:px-8 max-w-7xl mx-auto w-full flex-1 flex items-center">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 lg:gap-8 items-center w-full py-6 lg:py-8">
          {/* Left Editorial Text Column */}
          <div className="lg:col-span-6 space-y-6 sm:space-y-7">
            <h1 className="text-4xl sm:text-5xl lg:text-[68px] font-extrabold tracking-tight text-[#1E1B18] leading-[1.08]">
              <span className="block">Thú cưng</span>
              <span className="flex items-center gap-3.5 my-2">
                <span className="inline-flex items-center justify-center w-24 sm:w-32 h-12 sm:h-16 rounded-full bg-[#111834] overflow-hidden shrink-0 shadow-md">
                  <img
                    src="/images/landing/hero-pill-puppy.jpg"
                    alt="Thú cưng đáng yêu"
                    className="w-full h-full object-cover"
                  />
                </span>
                <span>thuần chủng</span>
              </span>
              <span className="block">&amp; phụ kiện</span>
            </h1>

            {/* Subtitle */}
            <p className="text-[#5C5650] text-sm sm:text-base lg:text-lg max-w-md leading-relaxed">
              Thú cưng khỏe mạnh có sổ tiêm phòng rõ ràng, thức ăn dinh dưỡng và phụ kiện chọn lọc cho người bạn bốn chân.
            </p>

            {/* CTAs */}
            <div className="flex flex-wrap items-center gap-5 pt-2">
              <Link
                href="/category/all"
                className="inline-flex items-center justify-center min-h-[48px] px-8 py-3.5 bg-[#111834] hover:bg-[#1c264f] text-white font-semibold text-sm sm:text-base rounded-full transition-colors shadow-md"
              >
                Khám phá ngay
              </Link>
              <Link
                href="/#pet-3d-viewer"
                className="inline-flex items-center gap-1.5 min-h-[48px] py-3 px-2 text-[#1E1B18] hover:text-[#C85A32] font-semibold text-sm sm:text-base transition-colors group"
              >
                <span>Xem mô hình 3D</span>
                <ArrowUpRight className="w-4 h-4 transition-transform group-hover:translate-x-0.5 group-hover:-translate-y-0.5" />
              </Link>
            </div>
          </div>

          {/* Right Pets Image + Floating 24/7 Support Card */}
          <div className="lg:col-span-6 relative flex justify-center lg:justify-end items-center">
            {/* Floating Support Badge */}
            <div className="hidden sm:flex flex-col items-center justify-center absolute top-3 right-3 lg:right-5 z-20 bg-[#111834] text-white rounded-2xl w-24 h-24 sm:w-28 sm:h-28 shadow-xl text-center px-2">
              <span className="text-2xl sm:text-3xl font-extrabold leading-none">24/7</span>
              <span className="text-[11px] sm:text-xs text-white/85 mt-1.5 font-medium leading-tight">
                Hỗ trợ tư vấn
              </span>
            </div>

            <div className="relative w-full max-w-[560px] lg:max-w-none flex items-center justify-center">
              <img
                src="/images/landing/hero-pets.jpg"
                alt="Chó Corgi và mèo cam đáng yêu"
                className="w-full h-auto max-h-[420px] lg:max-h-[480px] object-contain rounded-3xl select-none"
              />
            </div>
          </div>
        </div>
      </div>

      {/* Bottom Pastel Blue Strip */}
      <div className="bg-[#CED8E6] py-6 sm:py-7 px-4 sm:px-6 lg:px-8 relative z-10">
        <div className="max-w-7xl mx-auto grid grid-cols-1 md:grid-cols-12 items-center gap-5">
          {/* Left: Video / 3D Preview Thumbnail */}
          <div className="md:col-span-3 flex justify-center md:justify-start">
            <Link
              href="/studio-3d"
              className="relative w-40 h-24 rounded-2xl overflow-hidden shadow-md group block border-2 border-white/70"
              aria-label="Mở 3D Studio"
            >
              <img
                src="/images/landing/about-cat.jpg"
                alt="Xem 3D Studio"
                className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-300"
              />
              <div className="absolute inset-0 bg-[#111834]/25 flex items-center justify-center">
                <span className="w-10 h-10 rounded-full bg-white text-[#111834] flex items-center justify-center shadow-md group-hover:scale-110 transition-transform">
                  <Play className="w-4 h-4 fill-[#111834] ml-0.5" />
                </span>
              </div>
            </Link>
          </div>

          {/* Center: Slogan */}
          <div className="md:col-span-6 text-center space-y-1">
            <span className="text-xs font-semibold text-[#111834]/75 block">
              Mua sắm &amp; chăm sóc dễ dàng
            </span>
            <p className="text-base sm:text-lg font-extrabold text-[#1E1B18] leading-snug">
              Đầy đủ thú cưng, thức ăn và phụ kiện trong một điểm đến.
            </p>
          </div>

          {/* Right: Overlapping Circle Avatars */}
          <div className="md:col-span-3 flex justify-center md:justify-end">
            <Link href="/#about" className="flex items-center group" aria-label="Xem cam kết và showroom">
              <div className="w-16 h-16 rounded-full border-2 border-white overflow-hidden shadow-md bg-[#EFEAE2] z-10">
                <img
                  src="/images/landing/services-dog1.jpg"
                  alt="Thú cưng tại Pet Zone"
                  className="w-full h-full object-cover"
                />
              </div>
              <div className="relative w-16 h-16 rounded-full border-2 border-white overflow-hidden shadow-md -ml-4 z-20">
                <img
                  src="/images/landing/about-cat.jpg"
                  alt="Xem tiêu chuẩn Pet Zone"
                  className="w-full h-full object-cover"
                />
                <div className="absolute inset-0 bg-[#111834]/60 flex items-center justify-center text-center p-1">
                  <span className="text-[11px] font-semibold text-white leading-tight">
                    Cam kết
                  </span>
                </div>
              </div>
            </Link>
          </div>
        </div>
      </div>
    </section>
  );
};
