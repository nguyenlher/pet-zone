'use client';

import React, { useState, useRef, Suspense } from 'react';
import axios from 'axios';
import { useRouter, useSearchParams } from 'next/navigation';
import { Turnstile, type TurnstileInstance } from '@marsidev/react-turnstile';
import { PawPrint, Eye, EyeOff } from 'lucide-react';
import { authService } from '@/services/authService';

function LoginContent() {
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [error, setError] = useState('');
  const [isLoading, setIsLoading] = useState(false);
  const [captchaToken, setCaptchaToken] = useState<string | null>(null);
  const turnstileRef = useRef<TurnstileInstance | undefined>(undefined);
  const router = useRouter();
  const searchParams = useSearchParams();
  const callbackUrl = searchParams.get('callbackUrl') || '/';

  const handleLogin = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');

    if (!captchaToken) {
      setError('Vui lòng hoàn thành xác thực bảo mật (Captcha).');
      return;
    }

    setIsLoading(true);
    try {
      await authService.login(email.trim(), password, captchaToken);
      router.push(callbackUrl);
      router.refresh();
    } catch (err) {
      turnstileRef.current?.reset();
      setCaptchaToken(null);
      const serverMsg = axios.isAxiosError<{ message?: string }>(err)
        ? err.response?.data?.message
        : undefined;
      setError(
        serverMsg || 'Đăng nhập không thành công. Vui lòng kiểm tra lại thông tin.'
      );
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <div className="min-h-screen bg-[#F8F5F0] text-[#1E1B18] flex flex-col justify-center items-center px-4 py-12">
      <div className="w-full max-w-[480px] bg-white rounded-3xl p-6 sm:p-10 border border-[#1E1B18]/10 shadow-[0_2px_10px_rgba(30,27,24,0.05)]">
        {/* Brand Header */}
        <div className="text-center mb-8">
          <div className="w-12 h-12 rounded-full bg-[#C85A32]/15 text-[#C85A32] flex items-center justify-center mx-auto mb-3">
            <PawPrint className="w-6 h-6 fill-[#C85A32]" />
          </div>
          <span className="text-xs font-bold uppercase tracking-wider text-[#C85A32] block mb-1">
            Quản trị hệ thống
          </span>
          <h1 className="text-2xl sm:text-3xl font-extrabold text-[#1E1B18] tracking-tight">
            Pet Zone Admin
          </h1>
        </div>

        <form onSubmit={handleLogin} className="space-y-5">
          <div>
            <label className="block text-sm font-semibold text-[#1E1B18] mb-2">
              Địa chỉ email
            </label>
            <input
              type="email"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="admin@petzone.vn"
              className="w-full min-h-[44px] px-4 py-3 border border-[#1E1B18]/15 rounded-xl text-sm text-[#1E1B18] placeholder:text-[#5C5650]/60 bg-[#F8F5F0]/50 focus:outline-none focus:border-[#C85A32] transition-colors"
            />
          </div>

          <div>
            <label className="block text-sm font-semibold text-[#1E1B18] mb-2">
              Mật khẩu
            </label>
            <div className="relative">
              <input
                type={showPassword ? 'text' : 'password'}
                required
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="••••••••••••"
                className="w-full min-h-[44px] px-4 py-3 pr-11 border border-[#1E1B18]/15 rounded-xl text-sm text-[#1E1B18] placeholder:text-[#5C5650]/60 bg-[#F8F5F0]/50 focus:outline-none focus:border-[#C85A32] transition-colors"
              />
              <button
                type="button"
                onClick={() => setShowPassword(!showPassword)}
                tabIndex={-1}
                className="absolute right-2 top-1/2 -translate-y-1/2 p-2 text-[#5C5650] hover:text-[#1E1B18] cursor-pointer"
                aria-label={showPassword ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
              >
                {showPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
              </button>
            </div>
          </div>

          {error && (
            <div className="border border-red-200 bg-red-50/80 p-3.5 rounded-xl text-sm text-red-700 leading-relaxed">
              {error}
            </div>
          )}

          <div className="flex justify-center pt-1">
            <Turnstile
              ref={turnstileRef}
              siteKey={
                process.env.NEXT_PUBLIC_CAPTCHA_SITE_KEY || '1x00000000000000000000AA'
              }
              onSuccess={(token) => {
                setCaptchaToken(token);
                setError('');
              }}
              onExpire={() => setCaptchaToken(null)}
              onError={() => {
                setCaptchaToken(null);
                setError('Không thể kết nối dịch vụ xác thực Captcha.');
              }}
              options={{ theme: 'light', size: 'normal' }}
            />
          </div>

          <button
            type="submit"
            disabled={isLoading || !captchaToken}
            className="w-full min-h-[48px] bg-[#C85A32] hover:bg-[#A94724] text-white font-semibold py-3.5 text-sm rounded-full transition-colors disabled:opacity-50 disabled:cursor-not-allowed cursor-pointer shadow-sm"
          >
            {isLoading ? 'Đang đăng nhập...' : 'Đăng nhập quản trị'}
          </button>
        </form>

        <p className="text-center text-xs text-[#5C5650] mt-8">
          © {new Date().getFullYear()} Pet Zone Admin · Bảo mật phiên bằng httpOnly cookie.
        </p>
      </div>
    </div>
  );
}

export default function LoginPage() {
  return (
    <Suspense
      fallback={
        <div className="min-h-screen bg-[#F8F5F0] flex items-center justify-center text-sm text-[#5C5650]">
          Đang tải trang đăng nhập...
        </div>
      }
    >
      <LoginContent />
    </Suspense>
  );
}
