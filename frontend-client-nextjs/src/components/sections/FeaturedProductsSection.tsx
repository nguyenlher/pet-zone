'use client';

import React, { useState, useEffect, useRef } from 'react';
import Link from 'next/link';
import { fetchTopSellingProducts } from '@/services/storeService';
import { Product } from '@/types';
import { ProductCard } from '../ui/ProductCard';
import { ChevronLeft, ChevronRight, ArrowUpRight } from 'lucide-react';

export const FeaturedProductsSection: React.FC = () => {
  const [topProducts, setTopProducts] = useState<Product[]>([]);
  const [loading, setLoading] = useState(true);
  const [currentIndex, setCurrentIndex] = useState(0);
  const scrollRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    let isMounted = true;
    setLoading(true);

    fetchTopSellingProducts(10)
      .then((products) => {
        if (isMounted && products) {
          const sliced = products.slice(0, 10);
          const ranked = sliced.map((p) => ({
            ...p,
            badge: `Đã bán ${p.soldCount ?? 0}`,
          }));
          setTopProducts(ranked);
        }
      })
      .finally(() => {
        if (isMounted) setLoading(false);
      });

    return () => {
      isMounted = false;
    };
  }, []);

  const scrollToIndex = (index: number) => {
    if (!scrollRef.current) return;
    const firstCard = scrollRef.current.firstElementChild as HTMLElement;
    const cardStep = firstCard ? firstCard.offsetWidth + 20 : 320;
    scrollRef.current.scrollTo({ left: index * cardStep, behavior: 'smooth' });
    setCurrentIndex(index);
  };

  const checkScrollState = () => {
    if (!scrollRef.current) return;
    const { scrollLeft } = scrollRef.current;
    const firstCard = scrollRef.current.firstElementChild as HTMLElement;
    if (firstCard) {
      const cardStep = firstCard.offsetWidth + 20;
      const idx = Math.min(
        topProducts.length - 1,
        Math.max(0, Math.round(scrollLeft / cardStep))
      );
      setCurrentIndex(idx);
    }
  };

  const handleScrollPrev = () => {
    if (!scrollRef.current || topProducts.length === 0) return;
    const prev = (currentIndex - 1 + topProducts.length) % topProducts.length;
    scrollToIndex(prev);
  };

  const handleScrollNext = () => {
    if (!scrollRef.current || topProducts.length === 0) return;
    const next = (currentIndex + 1) % topProducts.length;
    scrollToIndex(next);
  };

  return (
    <section id="products" className="py-14 sm:py-20 px-4 sm:px-6 lg:px-8 max-w-7xl mx-auto">
      {/* Left-aligned Header + Manual Controls */}
      <div className="flex flex-col sm:flex-row sm:items-end justify-between mb-8 sm:mb-10 gap-4">
        <div>
          <span className="text-xs font-bold uppercase tracking-wider text-[#C85A32] block mb-1.5">
            Bán chạy nhất
          </span>
          <h2 className="text-2xl sm:text-4xl font-extrabold tracking-tight text-[#1E1B18]">
            Lựa chọn được tin dùng
          </h2>
        </div>

        <div className="flex items-center gap-3">
          {topProducts.length > 0 && (
            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={handleScrollPrev}
                className="w-11 h-11 flex items-center justify-center border border-[#1E1B18]/15 bg-white text-[#1E1B18] hover:bg-[#1E1B18] hover:text-white transition-colors cursor-pointer select-none rounded-full"
                title="Sản phẩm trước"
                aria-label="Sản phẩm trước"
              >
                <ChevronLeft className="w-4 h-4" />
              </button>
              <button
                type="button"
                onClick={handleScrollNext}
                className="w-11 h-11 flex items-center justify-center border border-[#1E1B18]/15 bg-white text-[#1E1B18] hover:bg-[#1E1B18] hover:text-white transition-colors cursor-pointer select-none rounded-full"
                title="Sản phẩm tiếp"
                aria-label="Sản phẩm tiếp"
              >
                <ChevronRight className="w-4 h-4" />
              </button>
            </div>
          )}

          <Link
            href="/category/all"
            className="inline-flex items-center gap-1.5 min-h-[44px] px-4 text-sm font-semibold text-[#1E1B18] hover:text-[#C85A32] transition-colors"
          >
            <span>Xem tất cả</span>
            <ArrowUpRight className="w-4 h-4" />
          </Link>
        </div>
      </div>

      {/* Loading Skeletons */}
      {loading && topProducts.length === 0 ? (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-5">
          {[...Array(4)].map((_, i) => (
            <div
              key={i}
              className="bg-white border border-[#1E1B18]/10 p-4 space-y-4 animate-pulse rounded-2xl"
            >
              <div className="aspect-square bg-[#EFEAE2] rounded-xl" />
              <div className="h-3.5 bg-[#EFEAE2] rounded-full w-3/4" />
              <div className="h-3.5 bg-[#EFEAE2] rounded-full w-1/2" />
            </div>
          ))}
        </div>
      ) : (
        <div
          ref={scrollRef}
          onScroll={checkScrollState}
          className="flex items-stretch gap-5 overflow-x-auto scroll-smooth snap-x snap-mandatory pb-2 pt-1 px-0.5"
          style={{ scrollbarWidth: 'none', msOverflowStyle: 'none' }}
        >
          {topProducts.map((product) => (
            <div
              key={product.id}
              className="w-[82%] sm:w-[calc(50%-10px)] lg:w-[calc(25%-15px)] shrink-0 snap-start"
            >
              <ProductCard product={product} />
            </div>
          ))}
        </div>
      )}
    </section>
  );
};
