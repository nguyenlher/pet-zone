'use client';

import React, { useMemo, useState } from 'react';
import Link from 'next/link';
import { usePathname, useRouter } from 'next/navigation';
import {
  LayoutDashboard,
  ShoppingCart,
  Users,
  LogOut,
  PawPrint,
  ChevronRight,
  ChevronDown,
  Package,
  ShoppingBag,
  Box,
  X,
} from 'lucide-react';
import { navItems } from '@/constants/navigation';
import { authService } from '@/services/authService';

const iconMap: Record<string, React.ComponentType<{ size?: number; className?: string }>> = {
  LayoutDashboard,
  ShoppingCart,
  Users,
  Package,
  PawPrint,
  ShoppingBag,
  Box,
};

interface SidebarProps {
  collapsed: boolean;
  mobileOpen: boolean;
  onToggle: () => void;
  onCloseMobile: () => void;
}

export default function Sidebar({
  collapsed,
  mobileOpen,
  onToggle,
  onCloseMobile,
}: SidebarProps) {
  const pathname = usePathname();
  const router = useRouter();
  const [userOpenDropdowns, setUserOpenDropdowns] = useState<Record<string, boolean>>({});

  // Dropdowns containing the active route open automatically; user toggles override.
  const openDropdowns = useMemo(() => {
    const autoOpen: Record<string, boolean> = {};
    navItems.forEach((item) => {
      if (item.hasDropdown && item.children?.some((child) => pathname === child.path)) {
        autoOpen[item.id] = true;
      }
    });
    return { ...autoOpen, ...userOpenDropdowns };
  }, [pathname, userOpenDropdowns]);

  const toggleDropdown = (itemId: string) => {
    setUserOpenDropdowns((prev) => ({
      ...prev,
      [itemId]: !openDropdowns[itemId],
    }));
  };

  const handleLogout = async () => {
    await authService.logout();
    router.push('/login');
    router.refresh();
  };

  return (
    <>
      {/* Mobile Backdrop */}
      {mobileOpen && (
        <div
          onClick={onCloseMobile}
          className="fixed inset-0 bg-[#1E1B18]/40 backdrop-blur-xs z-40 lg:hidden"
        />
      )}

      <aside
        className={`fixed top-0 left-0 h-screen flex flex-col bg-white border-r border-[#1E1B18]/10 transition-all duration-300 ease-in-out z-50 select-none ${
          collapsed ? 'lg:w-16' : 'lg:w-64'
        } w-64 ${mobileOpen ? 'translate-x-0' : '-translate-x-full lg:translate-x-0'}`}
      >
        {/* Brand Header */}
        <div className="flex items-center gap-2.5 px-4 h-16 border-b border-[#1E1B18]/10">
          <div className="w-8 h-8 rounded-full bg-[#C85A32]/15 flex items-center justify-center text-[#C85A32] shrink-0">
            <PawPrint size={16} className="fill-[#C85A32]" />
          </div>
          {!collapsed && (
            <div className="flex items-center gap-2 overflow-hidden">
              <span className="font-extrabold text-base tracking-tight text-[#1E1B18]">
                Pet Zone
              </span>
              <span className="text-[11px] text-[#5C5650] font-semibold border-l border-[#1E1B18]/15 pl-2">
                Admin
              </span>
            </div>
          )}

          {/* Desktop Collapse Button */}
          <button
            type="button"
            onClick={onToggle}
            className="ml-auto hidden lg:flex w-8 h-8 items-center justify-center rounded-full text-[#5C5650] hover:text-[#1E1B18] hover:bg-[#EFEAE2] transition-colors cursor-pointer"
            title={collapsed ? 'Mở rộng thanh bên' : 'Thu gọn thanh bên'}
            aria-label={collapsed ? 'Mở rộng thanh bên' : 'Thu gọn thanh bên'}
          >
            <ChevronRight
              size={14}
              className={`transition-transform duration-200 ${collapsed ? '' : 'rotate-180'}`}
            />
          </button>

          {/* Mobile Close Button */}
          <button
            type="button"
            onClick={onCloseMobile}
            className="ml-auto lg:hidden w-9 h-9 flex items-center justify-center rounded-full text-[#5C5650] hover:text-[#1E1B18] hover:bg-[#EFEAE2] transition-colors cursor-pointer"
            aria-label="Đóng menu"
          >
            <X size={16} />
          </button>
        </div>

        {/* Navigation */}
        <nav className="flex-1 overflow-y-auto py-4 px-2.5 space-y-1">
          {navItems.map((item) => {
            const Icon = iconMap[item.icon] || LayoutDashboard;
            const isActive = pathname === item.path;
            const hasChildren = item.hasDropdown && item.children;
            const isDropdownOpen = openDropdowns[item.id];
            const isAnyChildActive = Boolean(
              hasChildren && item.children?.some((child) => pathname === child.path)
            );

            if (hasChildren && item.children) {
              return (
                <div key={item.id} className="space-y-1">
                  <button
                    type="button"
                    onClick={() => toggleDropdown(item.id)}
                    className={`w-full flex items-center gap-3 px-3 py-2.5 rounded-xl text-sm font-semibold transition-colors cursor-pointer ${
                      isAnyChildActive
                        ? 'bg-[#EFEAE2] text-[#1E1B18]'
                        : 'text-[#5C5650] hover:bg-[#F8F5F0] hover:text-[#1E1B18]'
                    }`}
                  >
                    <Icon size={18} className={isAnyChildActive ? 'text-[#C85A32]' : ''} />
                    {!collapsed && (
                      <>
                        <span className="flex-1 text-left truncate">{item.label}</span>
                        <ChevronDown
                          size={15}
                          className={`transition-transform duration-200 ${
                            isDropdownOpen ? 'rotate-180' : ''
                          }`}
                        />
                      </>
                    )}
                  </button>

                  {!collapsed && isDropdownOpen && (
                    <div className="pl-4 space-y-1">
                      {item.children.map((child) => {
                        const ChildIcon = iconMap[child.icon] || Package;
                        const childActive = pathname === child.path;
                        return (
                          <Link
                            key={child.id}
                            href={child.path}
                            onClick={onCloseMobile}
                            className={`flex items-center gap-2.5 px-3 py-2 rounded-xl text-xs font-semibold transition-colors ${
                              childActive
                                ? 'bg-[#C85A32] text-white shadow-xs'
                                : 'text-[#5C5650] hover:bg-[#F8F5F0] hover:text-[#1E1B18]'
                            }`}
                          >
                            <ChildIcon size={15} />
                            <span className="truncate">{child.label}</span>
                          </Link>
                        );
                      })}
                    </div>
                  )}
                </div>
              );
            }

            return (
              <Link
                key={item.id}
                href={item.path}
                onClick={onCloseMobile}
                className={`flex items-center gap-3 px-3 py-2.5 rounded-xl text-sm font-semibold transition-colors ${
                  isActive
                    ? 'bg-[#C85A32] text-white shadow-xs'
                    : 'text-[#5C5650] hover:bg-[#F8F5F0] hover:text-[#1E1B18]'
                }`}
              >
                <Icon size={18} className="shrink-0" />
                {!collapsed && <span className="truncate">{item.label}</span>}
              </Link>
            );
          })}
        </nav>

        {/* Logout Footer */}
        <div className="p-2.5 border-t border-[#1E1B18]/10">
          <button
            type="button"
            onClick={handleLogout}
            className="w-full flex items-center gap-3 px-3 py-2.5 rounded-xl text-sm font-semibold text-[#5C5650] hover:bg-red-50 hover:text-red-700 transition-colors cursor-pointer"
          >
            <LogOut size={18} className="shrink-0" />
            {!collapsed && <span>Đăng xuất</span>}
          </button>
        </div>
      </aside>
    </>
  );
}
