'use client';

import React, { useState, useRef, useEffect } from 'react';
import Link from 'next/link';
import { useSession, signOut } from 'next-auth/react';
import {
  User,
  LogOut,
  ShoppingBag,
  Heart,
  UserPlus,
  LogIn,
  ChevronDown,
} from 'lucide-react';
import { motion, AnimatePresence } from 'framer-motion';

export const UserMenu: React.FC = () => {
  const { data: session, status } = useSession();
  const [isOpen, setIsOpen] = useState(false);
  const menuRef = useRef<HTMLDivElement>(null);

  // Close dropdown on click outside
  useEffect(() => {
    const handleClickOutside = (e: MouseEvent) => {
      if (menuRef.current && !menuRef.current.contains(e.target as Node)) {
        setIsOpen(false);
      }
    };
    document.addEventListener('mousedown', handleClickOutside);
    return () => document.removeEventListener('mousedown', handleClickOutside);
  }, []);

  // If session expired or refresh failed, silently clean up session cookie
  useEffect(() => {
    if ((session as { error?: string } | null)?.error === 'RefreshAccessTokenError') {
      signOut({ redirect: false });
    }
  }, [session]);

  const user = session?.user;

  return (
    <div className="relative" ref={menuRef}>
      {status === 'authenticated' && user ? (
        // Authenticated User Avatar Button
        <button
          onClick={() => setIsOpen(!isOpen)}
          className="flex items-center gap-2 px-3.5 py-1.5 border border-[#111834]/15 bg-white/80 hover:bg-white text-[#111834] text-xs font-semibold rounded-full transition-colors cursor-pointer"
          aria-label="Menu tài khoản"
        >
          {user.image ? (
            <img
              src={user.image}
              alt={user.name || 'User'}
              className="w-5 h-5 rounded-full object-cover border border-[#111834]/10"
            />
          ) : (
            <div className="w-5 h-5 bg-[#111834] text-white flex items-center justify-center text-[10px] font-bold uppercase rounded-full">
              {user.name ? user.name.charAt(0) : 'U'}
            </div>
          )}
          <span className="text-xs font-semibold text-[#111834] hidden sm:inline max-w-[100px] truncate">
            {user.name || 'Tài khoản'}
          </span>
          <ChevronDown
            className={`w-3.5 h-3.5 text-[#6B6E78] transition-transform hidden sm:inline ${
              isOpen ? 'rotate-180' : ''
            }`}
          />
        </button>
      ) : (
        // Unauthenticated User Button
        <button
          onClick={() => setIsOpen(!isOpen)}
          className="flex items-center gap-2 px-4 py-2 border border-[#111834]/20 bg-transparent hover:bg-white/80 text-[#111834] text-xs font-semibold rounded-full transition-colors cursor-pointer"
          aria-label="Tài khoản & Đăng nhập"
        >
          <User className="w-3.5 h-3.5" />
          <span className="text-xs font-semibold hidden sm:inline">Tài khoản</span>
          <ChevronDown
            className={`w-3 h-3 text-[#6B6E78] transition-transform ${
              isOpen ? 'rotate-180' : ''
            }`}
          />
        </button>
      )}

      {/* Dropdown Menu */}
      <AnimatePresence>
        {isOpen && (
          <motion.div
            initial={{ opacity: 0, y: 6 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: 6 }}
            transition={{ duration: 0.15, ease: 'easeOut' }}
            className="absolute right-0 mt-2 w-60 bg-white border border-[#111834]/10 shadow-[0_14px_34px_rgba(17,24,52,0.1)] p-0 z-50 rounded-2xl overflow-hidden text-[#1D1F24]"
          >
            {status === 'authenticated' && user ? (
              // Authenticated Dropdown Menu
              <div>
                {/* User Header */}
                <div className="p-3.5 bg-[#FBF9FA] border-b border-[#111834]/5 flex items-center gap-2.5">
                  {user.image ? (
                    <img
                      src={user.image}
                      alt="Avatar"
                      className="w-8 h-8 rounded-full object-cover border border-[#111834]/10"
                    />
                  ) : (
                    <div className="w-8 h-8 bg-[#111834] text-white flex items-center justify-center font-bold text-xs rounded-full">
                      {user.name ? user.name.charAt(0) : 'P'}
                    </div>
                  )}
                  <div className="flex-1 overflow-hidden">
                    <p className="font-bold text-[#1D1F24] text-xs truncate">
                      {user.name || 'Thành viên'}
                    </p>
                    <p className="text-[11px] text-[#6B6E78] truncate">{user.email}</p>
                  </div>
                </div>

                <div className="py-1.5">
                  <Link
                    href="/account/orders"
                    onClick={() => setIsOpen(false)}
                    className="flex items-center gap-2.5 min-h-[44px] px-3.5 py-2 text-xs font-medium text-[#5C5650] hover:text-[#1E1B18] hover:bg-[#F8F5F0] transition-colors"
                  >
                    <ShoppingBag className="w-3.5 h-3.5 text-[#C85A32]" />
                    <span>Đơn hàng của tôi</span>
                  </Link>
                </div>

                <div className="border-t border-[#111834]/5 py-1.5">
                  <button
                    onClick={() => {
                      setIsOpen(false);
                      signOut({ callbackUrl: '/' });
                    }}
                    className="w-full flex items-center gap-2.5 px-3.5 py-2 text-xs font-semibold text-[#5B5E66] hover:text-[#111834] hover:bg-[#FBF9FA] transition-colors cursor-pointer text-left"
                  >
                    <LogOut className="w-3.5 h-3.5 text-[#6B6E78]" />
                    <span>Đăng xuất</span>
                  </button>
                </div>
              </div>
            ) : (
              // Unauthenticated Dropdown Menu
              <div className="p-3.5 space-y-2">
                <Link
                  href="/auth/signin"
                  onClick={() => setIsOpen(false)}
                  className="w-full flex items-center justify-center gap-2 py-2.5 bg-[#111834] text-white text-xs font-semibold hover:bg-[#1c264f] transition-colors rounded-full"
                >
                  <LogIn className="w-3.5 h-3.5" />
                  <span>Đăng Nhập</span>
                </Link>

                <Link
                  href="/auth/register"
                  onClick={() => setIsOpen(false)}
                  className="w-full flex items-center justify-center gap-2 py-2 border border-[#111834]/15 text-[#111834] text-xs font-semibold hover:bg-[#FBF9FA] transition-colors rounded-full"
                >
                  <UserPlus className="w-3.5 h-3.5 text-[#E58A94]" />
                  <span>Đăng Ký</span>
                </Link>

                <div className="border-t border-[#111834]/5 pt-2 mt-2">
                  <Link
                    href="/order/lookup"
                    onClick={() => setIsOpen(false)}
                    className="flex items-center gap-2 px-1 py-1.5 text-xs font-medium text-[#6B6E78] hover:text-[#111834] transition-colors"
                  >
                    <ShoppingBag className="w-3.5 h-3.5 text-[#E58A94]" />
                    <span>Tra cứu đơn hàng (khách)</span>
                  </Link>
                </div>
              </div>
            )}
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
};
