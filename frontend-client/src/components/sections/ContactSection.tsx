'use client';

import React from 'react';
import { MapPin, Mail, Clock, Phone } from 'lucide-react';

export const ContactSection: React.FC = () => {
  return (
    <section id="contact" className="py-14 sm:py-20 px-4 sm:px-6 lg:px-8 max-w-7xl mx-auto scroll-mt-20">
      {/* Header */}
      <div className="mb-8 sm:mb-10 max-w-2xl">
        <span className="text-xs font-bold uppercase tracking-wider text-[#C85A32] block mb-1.5">
          Liên hệ &amp; Showroom
        </span>
        <h2 className="text-2xl sm:text-4xl font-extrabold tracking-tight text-[#1E1B18]">
          Ghé thăm showroom Pet Zone
        </h2>
      </div>

      {/* Main Grid: Contact Info Cards + Map Iframe */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 lg:gap-8 items-stretch">
        {/* Left Column: Contact Cards */}
        <div className="lg:col-span-5 flex flex-col justify-between gap-4">
          <div className="p-5 sm:p-6 bg-white border border-[#1E1B18]/10 rounded-2xl shadow-[0_2px_10px_rgba(30,27,24,0.05)] flex items-start gap-4">
            <div className="w-11 h-11 bg-[#EFEAE2] flex items-center justify-center text-[#C85A32] shrink-0 rounded-xl">
              <MapPin className="w-5 h-5" />
            </div>
            <div className="space-y-1">
              <span className="text-xs font-semibold text-[#5C5650] block">Địa chỉ showroom</span>
              <h3 className="font-bold text-[#1E1B18] text-sm leading-snug">
                123 Đường Nguyễn Huệ, Phường Bến Nghé, Quận 1, TP. Hồ Chí Minh
              </h3>
            </div>
          </div>

          <div className="p-5 sm:p-6 bg-white border border-[#1E1B18]/10 rounded-2xl shadow-[0_2px_10px_rgba(30,27,24,0.05)] flex items-start gap-4">
            <div className="w-11 h-11 bg-[#EFEAE2] flex items-center justify-center text-[#1E1B18] shrink-0 rounded-xl">
              <Phone className="w-5 h-5" />
            </div>
            <div className="space-y-1">
              <span className="text-xs font-semibold text-[#5C5650] block">Điện thoại tư vấn</span>
              <a
                href="tel:0907318993"
                className="font-bold text-[#1E1B18] text-sm hover:text-[#C85A32] transition-colors block"
              >
                0907318993
              </a>
            </div>
          </div>

          <div className="p-5 sm:p-6 bg-white border border-[#1E1B18]/10 rounded-2xl shadow-[0_2px_10px_rgba(30,27,24,0.05)] flex items-start gap-4">
            <div className="w-11 h-11 bg-[#EFEAE2] flex items-center justify-center text-[#1E1B18] shrink-0 rounded-xl">
              <Mail className="w-5 h-5" />
            </div>
            <div className="space-y-1 min-w-0">
              <span className="text-xs font-semibold text-[#5C5650] block">Email liên hệ</span>
              <a
                href="mailto:nguyenlher@gmail.com"
                className="font-bold text-[#1E1B18] text-sm hover:text-[#C85A32] transition-colors break-all block"
              >
                nguyenlher@gmail.com
              </a>
            </div>
          </div>

          <div className="p-5 sm:p-6 bg-white border border-[#1E1B18]/10 rounded-2xl shadow-[0_2px_10px_rgba(30,27,24,0.05)] flex items-start gap-4">
            <div className="w-11 h-11 bg-[#2F6B4F]/10 flex items-center justify-center text-[#2F6B4F] shrink-0 rounded-xl">
              <Clock className="w-5 h-5" />
            </div>
            <div className="space-y-1">
              <span className="text-xs font-semibold text-[#5C5650] block">Giờ hoạt động</span>
              <p className="font-bold text-[#1E1B18] text-sm">
                08:30 — 21:30 (Thứ Hai — Chủ Nhật)
              </p>
              <p className="text-xs text-[#5C5650]">
                Phục vụ liên tục tất cả các ngày trong tuần.
              </p>
            </div>
          </div>
        </div>

        {/* Right Column: Embedded Google Map Iframe */}
        <div className="lg:col-span-7 flex flex-col">
          <div className="relative w-full h-[360px] sm:h-[420px] lg:h-full min-h-[360px] rounded-2xl overflow-hidden border border-[#1E1B18]/10 bg-[#EFEAE2] shadow-[0_2px_10px_rgba(30,27,24,0.05)]">
            <iframe
              title="Vị trí Showroom Pet Zone"
              src="https://www.google.com/maps/embed?pb=!1m18!1m12!1m3!1d3919.424167419728!2d106.70175551480082!3d10.774943992322645!2m3!1f0!2f0!3f0!3m2!1i1024!2i768!4f13.1!3m3!1m2!1s0x31752f4167e4125b%3A0xb3a8241473215286!2zTmd1eeG7hW4gSHXhu4csIELhur9uIE5naMOpLCBRdeG6rW4gMSwgSOG7kyBDaMOtIE1pbmgsIFZp4buHdCBOYW0!5e0!3m2!1svi!2s!4v1650000000000!5m2!1svi!2s"
              width="100%"
              height="100%"
              style={{ border: 0 }}
              allowFullScreen
              loading="lazy"
              referrerPolicy="no-referrer-when-downgrade"
              className="w-full h-full block"
            />
          </div>
        </div>
      </div>
    </section>
  );
};
