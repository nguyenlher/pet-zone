'use client';

import React from 'react';
import { Menu } from 'lucide-react';
import { useQuery } from '@tanstack/react-query';
import { authService } from '@/services/authService';

interface TopBarProps {
  pageTitle: string;
  onOpenMobileMenu: () => void;
}

export default function TopBar({ pageTitle, onOpenMobileMenu }: TopBarProps) {
  const { data } = useQuery({
    queryKey: ['admin-me'],
    queryFn: authService.getMe,
    staleTime: 5 * 60 * 1000,
    retry: false,
  });

  const user = data?.user;
  const displayName = user?.name || user?.preferred_username || 'Admin';
  const displayEmail = user?.email || 'admin@petzone.vn';
  const initials = displayName.slice(0, 2).toUpperCase();

  return (
    <header className="h-16 bg-white/90 backdrop-blur-md border-b border-[#1E1B18]/10 flex items-center justify-between px-4 sm:px-6 sticky top-0 z-30 select-none">
      <div className="flex items-center gap-3">
        <button
          type="button"
          onClick={onOpenMobileMenu}
          className="lg:hidden w-10 h-10 rounded-full border border-[#1E1B18]/10 bg-white flex items-center justify-center text-[#1E1B18] hover:bg-[#EFEAE2] transition-colors cursor-pointer"
          aria-label="Mở menu quản trị"
        >
          <Menu size={18} />
        </button>
        <h1 className="text-base font-bold text-[#1E1B18] tracking-tight">
          {pageTitle}
        </h1>
      </div>

      <div className="flex items-center gap-3">
        <div className="flex items-center gap-2.5 px-3 py-1.5 rounded-full border border-[#1E1B18]/10 bg-[#F8F5F0]">
          <div className="w-7 h-7 rounded-full bg-[#1E1B18] flex items-center justify-center text-white text-xs font-bold">
            {initials}
          </div>
          <div className="text-left hidden sm:block pr-1">
            <p className="text-xs font-bold text-[#1E1B18] leading-none">
              {displayName}
            </p>
            <p className="text-[11px] text-[#5C5650] mt-0.5 leading-none">
              {displayEmail}
            </p>
          </div>
        </div>
      </div>
    </header>
  );
}
