'use client';

import React from 'react';
import Link from 'next/link';
import { motion } from 'framer-motion';
import { PawPrint } from 'lucide-react';

export const ServicesSection: React.FC = () => {
  return (
    <section id="services" className="py-16 sm:py-24 px-4 sm:px-6 lg:px-8 max-w-7xl mx-auto">
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-12 lg:gap-16 items-center">
        {/* Left: Content (Dogtober Services style) */}
        <motion.div
          initial={{ opacity: 0, x: -16 }}
          whileInView={{ opacity: 1, x: 0 }}
          viewport={{ once: true }}
          transition={{ duration: 0.5 }}
          className="lg:col-span-6 space-y-5"
        >
          <span className="text-sm font-semibold text-[#E58A94] block">
            Sản phẩm chọn lọc
          </span>

          <h2 className="text-3xl sm:text-4xl lg:text-[42px] font-extrabold tracking-tight text-[#1D1F24] leading-[1.15]">
            <span className="block">Đầy đủ mọi thứ</span>
            <span className="flex items-center gap-2.5 mt-1">
              <PawPrint className="w-8 h-8 sm:w-9 sm:h-9 text-[#E58A94] fill-[#E58A94] -rotate-12 shrink-0" />
              <span>cho thú cưng của bạn</span>
            </span>
          </h2>

          <p className="text-[#5B5E66] text-sm leading-relaxed max-w-lg">
            Từ thức ăn hạt hữu cơ, pate dinh dưỡng đến quần áo thời trang, nhà chuồng gỗ và đồ chơi thông minh — tất cả đều sẵn hàng và giao nhanh tận nơi.
          </p>

          <div className="pt-2">
            <Link
              href="/category/all"
              className="inline-flex items-center justify-center px-7 py-3.5 bg-[#111834] hover:bg-[#1c264f] text-white font-semibold text-xs sm:text-sm rounded-full transition-all shadow-md hover:shadow-lg"
            >
              Xem tất cả sản phẩm
            </Link>
          </div>
        </motion.div>

        {/* Right: Overlapping Sage + Peach Collage with Pink Pill Badge */}
        <motion.div
          initial={{ opacity: 0, x: 16 }}
          whileInView={{ opacity: 1, x: 0 }}
          viewport={{ once: true }}
          transition={{ duration: 0.5 }}
          className="lg:col-span-6 flex justify-center"
        >
          <div className="relative w-full max-w-[460px] pb-10">
            {/* Back Sage Green Card */}
            <div className="w-[74%] ml-auto aspect-square rounded-3xl bg-[#CFE0C8] overflow-hidden shadow-[0_14px_34px_rgba(17,24,52,0.08)]">
              <img
                src="/images/landing/services-dog1.jpg"
                alt="Chú chó khỏe mạnh tại Pet Zone"
                className="w-full h-full object-cover"
                loading="lazy"
              />
            </div>

            {/* Front Peach Beige Card */}
            <div className="w-[48%] aspect-square rounded-2xl bg-[#EED5BD] border-4 border-[#FBF9FA] overflow-hidden shadow-[0_16px_38px_rgba(17,24,52,0.12)] absolute left-0 bottom-4 z-10">
              <img
                src="/images/landing/services-dog2.jpg"
                alt="Cún Dachshund đáng yêu"
                className="w-full h-full object-cover"
                loading="lazy"
              />
            </div>

            {/* Floating Pink Pill Badge */}
            <div className="absolute right-0 bottom-0 z-20 bg-[#E58A94] text-white rounded-full py-2.5 pl-2.5 pr-6 shadow-lg flex items-center gap-3 max-w-[270px]">
              <div className="w-10 h-10 rounded-full overflow-hidden border-2 border-white/80 shrink-0 bg-[#111834]">
                <img
                  src="/images/landing/hero-pill-puppy.jpg"
                  alt="Pet Health"
                  className="w-full h-full object-cover"
                />
              </div>
              <div className="min-w-0">
                <p className="text-xs font-bold leading-tight">Đa dạng danh mục</p>
                <p className="text-[11px] text-white/90 truncate">Thú cưng, Thức ăn &amp; Phụ kiện</p>
              </div>
            </div>
          </div>
        </motion.div>
      </div>
    </section>
  );
};
