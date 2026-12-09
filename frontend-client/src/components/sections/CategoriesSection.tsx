'use client';

import React, { useState, useEffect } from 'react';
import Link from 'next/link';
import { STORE_CATEGORIES } from '@/constants/categories';
import { fetchStoreCategories } from '@/services/storeService';
import { Category } from '@/types';
import { ArrowUpRight, ShieldCheck } from 'lucide-react';

export const CategoriesSection: React.FC = () => {
  const [categories, setCategories] = useState<Category[]>(STORE_CATEGORIES);

  useEffect(() => {
    let isMounted = true;
    fetchStoreCategories().then((liveCategories) => {
      if (isMounted && liveCategories) {
        setCategories(liveCategories);
      }
    });
    return () => {
      isMounted = false;
    };
  }, []);

  const petCategory = categories.find((c) => c.slug === 'thu-cung') || categories[0];
  const supplyCategories = categories.filter((c) => c.slug !== 'thu-cung').slice(0, 4);

  return (
    <section id="categories" className="py-14 sm:py-20 px-4 sm:px-6 lg:px-8 max-w-7xl mx-auto">
      {/* Left-aligned Header */}
      <div className="flex flex-col sm:flex-row sm:items-end justify-between mb-8 sm:mb-10 gap-4">
        <div>
          <span className="text-xs font-bold uppercase tracking-wider text-[#C85A32] block mb-1.5">
            Hai thế giới tại Pet Zone
          </span>
          <h2 className="text-2xl sm:text-4xl font-extrabold tracking-tight text-[#1E1B18]">
            Chọn theo nhu cầu của bạn
          </h2>
        </div>
        <Link
          href="/category/all"
          className="inline-flex items-center gap-1.5 text-sm font-semibold text-[#1E1B18] hover:text-[#C85A32] transition-colors min-h-[44px]"
        >
          <span>Xem tất cả danh mục</span>
          <ArrowUpRight className="w-4 h-4" />
        </Link>
      </div>

      {/* Asymmetric Bento: 6 cols Featured Live Pets + 6 cols 2x2 Supplies */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-5">
        {petCategory && (
          <Link
            href={`/category/${petCategory.slug}`}
            className="lg:col-span-6 group bg-white border border-[#1E1B18]/10 rounded-2xl p-5 sm:p-6 flex flex-col justify-between shadow-[0_2px_10px_rgba(30,27,24,0.05)] hover:border-[#1E1B18]/30 transition-all"
          >
            <div className="flex items-start justify-between gap-3">
              <div className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-[#2F6B4F]/10 text-[#2F6B4F] text-xs font-semibold">
                <ShieldCheck className="w-3.5 h-3.5" />
                <span>{petCategory.count} • Có hồ sơ tiêm phòng</span>
              </div>
              <span className="w-10 h-10 rounded-full border border-[#1E1B18]/15 bg-[#F8F5F0] group-hover:bg-[#1E1B18] group-hover:text-white flex items-center justify-center transition-colors shrink-0">
                <ArrowUpRight className="w-4 h-4" />
              </span>
            </div>

            <div className="my-5 relative w-full aspect-[16/10] rounded-xl overflow-hidden bg-[#EFEAE2]">
              <img
                src={petCategory.image}
                alt={petCategory.name}
                className="w-full h-full object-cover transition-transform duration-500 ease-out group-hover:scale-105"
                loading="lazy"
              />
            </div>

            <div>
              <h3 className="text-xl sm:text-2xl font-extrabold text-[#1E1B18] group-hover:text-[#C85A32] transition-colors">
                {petCategory.name}
              </h3>
              <p className="text-sm text-[#5C5650] mt-1.5 leading-relaxed">
                {petCategory.description}
              </p>
            </div>
          </Link>
        )}

        {/* Right 2x2 Grid for Merchandise */}
        <div className="lg:col-span-6 grid grid-cols-1 sm:grid-cols-2 gap-5">
          {supplyCategories.map((cat) => (
            <Link
              key={cat.id}
              href={`/category/${cat.slug}`}
              className="group bg-white border border-[#1E1B18]/10 rounded-2xl p-4 sm:p-5 flex flex-col justify-between shadow-[0_2px_10px_rgba(30,27,24,0.05)] hover:border-[#1E1B18]/30 transition-all"
            >
              <div className="flex items-center justify-between gap-2">
                <span className="px-2.5 py-1 text-xs font-semibold text-[#5C5650] bg-[#EFEAE2] rounded-full">
                  {cat.count}
                </span>
                <span className="w-9 h-9 rounded-full border border-[#1E1B18]/10 bg-[#F8F5F0] group-hover:bg-[#1E1B18] group-hover:text-white flex items-center justify-center transition-colors shrink-0">
                  <ArrowUpRight className="w-4 h-4" />
                </span>
              </div>

              <div className="my-4 relative w-full h-32 rounded-xl overflow-hidden bg-[#EFEAE2]">
                <img
                  src={cat.image}
                  alt={cat.name}
                  className="w-full h-full object-cover transition-transform duration-500 ease-out group-hover:scale-105"
                  loading="lazy"
                />
              </div>

              <div>
                <h3 className="text-base font-bold text-[#1E1B18] group-hover:text-[#C85A32] transition-colors">
                  {cat.name}
                </h3>
                <p className="text-xs text-[#5C5650] mt-1 line-clamp-2 leading-relaxed">
                  {cat.description}
                </p>
              </div>
            </Link>
          ))}
        </div>
      </div>
    </section>
  );
};
