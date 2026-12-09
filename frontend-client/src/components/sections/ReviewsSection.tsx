'use client';

import React from 'react';
import { Star } from 'lucide-react';

interface ReviewItem {
  name: string;
  quote: string;
  avatar: string;
}

const REVIEWS_ROW_1: ReviewItem[] = [
  {
    name: 'Minh Anh',
    quote: 'Sản phẩm rất chất lượng, bé Corgi nhà mình cực kỳ thích hạt hữu cơ ở đây.',
    avatar: '/images/landing/about-puppy.jpg',
  },
  {
    name: 'Hoàng Nam',
    quote: 'Giao hàng nhanh, đóng gói cẩn thận. Trải nghiệm xem 3D trước khi đặt rất tiện.',
    avatar: '/images/landing/services-dog1.jpg',
  },
  {
    name: 'Thảo Vy',
    quote: 'Đội ngũ tư vấn nhiệt tình, giúp mình chọn đúng kích cỡ phụ kiện cho bé mèo.',
    avatar: '/images/landing/about-cat.jpg',
  },
];

const REVIEWS_ROW_2: ReviewItem[] = [
  {
    name: 'Khánh Linh',
    quote: 'Màu sắc phụ kiện dịu nhẹ, chất liệu an toàn. Sẽ tiếp tục ủng hộ Pet Zone.',
    avatar: '/images/landing/services-dog2.jpg',
  },
  {
    name: 'Quốc Bảo',
    quote: 'Bé Golden nhà mình ăn ngon miệng hơn hẳn từ khi đổi sang dòng thức ăn mới.',
    avatar: '/images/landing/hero-pill-puppy.jpg',
  },
  {
    name: 'Ngọc Hân',
    quote: 'Website dễ mua sắm, đặt bé Poodle kèm chuồng và hạt giao tới rất nhanh.',
    avatar: '/images/landing/hero-pets.jpg',
  },
];

const ReviewCard: React.FC<{ item: ReviewItem }> = ({ item }) => (
  <div className="bg-white rounded-2xl p-4 border border-[#111834]/5 shadow-[0_6px_24px_rgba(17,24,52,0.04)] flex items-start gap-3.5">
    <img
      src={item.avatar}
      alt={item.name}
      className="w-14 h-14 rounded-xl object-cover shrink-0 bg-[#EAE2E4]"
      loading="lazy"
    />
    <div className="min-w-0 flex-1 space-y-1">
      <div className="flex items-center gap-0.5">
        {[...Array(5)].map((_, idx) => (
          <Star key={idx} className="w-3.5 h-3.5 fill-[#F5B841] text-[#F5B841]" />
        ))}
      </div>
      <p className="text-xs text-[#5B5E66] leading-relaxed line-clamp-2">
        {item.quote}
      </p>
      <p className="text-xs font-bold text-[#1D1F24] pt-0.5">
        {item.name}
      </p>
    </div>
  </div>
);

export const ReviewsSection: React.FC = () => {
  return (
    <section id="reviews" className="py-16 sm:py-20 px-4 sm:px-6 lg:px-8 max-w-7xl mx-auto scroll-mt-20">
      <div className="text-center mb-12">
        <span className="text-sm font-semibold text-[#E58A94] block mb-1.5">
          Cảm nhận thực tế
        </span>
        <h2 className="text-3xl sm:text-4xl font-extrabold tracking-tight text-[#1D1F24]">
          Đánh giá từ khách hàng
        </h2>
      </div>

      <div className="space-y-5">
        <div className="grid grid-cols-1 md:grid-cols-3 gap-5">
          {REVIEWS_ROW_1.map((item) => (
            <ReviewCard key={item.name} item={item} />
          ))}
        </div>
        <div className="grid grid-cols-1 md:grid-cols-3 gap-5 md:px-10">
          {REVIEWS_ROW_2.map((item) => (
            <ReviewCard key={item.name} item={item} />
          ))}
        </div>
      </div>
    </section>
  );
};
