'use client';

import React, { useState, useRef, Suspense } from 'react';
import Link from 'next/link';
import { useSearchParams, useRouter } from 'next/navigation';
import { signIn } from 'next-auth/react';
import { ArrowLeft, Eye, EyeOff } from 'lucide-react';
import confetti from 'canvas-confetti';
import { TurnstileCaptcha } from '@/components/ui/TurnstileCaptcha';
import type { TurnstileInstance } from '@marsidev/react-turnstile';

function SignInContent() {
  const searchParams = useSearchParams();
  const router = useRouter();
  const callbackUrl = searchParams.get('callbackUrl') || '/';

  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [rememberMe, setRememberMe] = useState(true);
  const [loading, setLoading] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [isSuccess, setIsSuccess] = useState(false);

  const [captchaToken, setCaptchaToken] = useState<string | null>(null);
  const turnstileRef = useRef<TurnstileInstance | undefined>(undefined);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!username.trim() || !password) {
      setFormError('Vui lòng nhập địa chỉ email và mật khẩu.');
      return;
    }

    if (!captchaToken) {
      setFormError('Vui lòng hoàn thành xác thực bảo mật (Captcha).');
      return;
    }

    setLoading(true);
    setFormError(null);

    try {
      const result = await signIn('keycloak-credentials', {
        username: username.trim(),
        password,
        captchaToken,
        redirect: false,
        callbackUrl,
      });

      if (result?.error) {
        console.error('[SignIn] NextAuth signin error:', result.error, result);
        turnstileRef.current?.reset();
        setCaptchaToken(null);
        setFormError(
          result.error === 'CredentialsSignin' ||
          result.error === 'Configuration' ||
          result.error === 'CallbackRouteError'
            ? 'Tên đăng nhập hoặc mật khẩu không chính xác.'
            : 'Đăng nhập không thành công. Vui lòng kiểm tra lại thông tin tài khoản.'
        );
        setLoading(false);
      } else {
        setIsSuccess(true);
        confetti({
          particleCount: 50,
          spread: 60,
          origin: { y: 0.7 },
          colors: ['#C85A32', '#2F6B4F', '#1E1B18'],
        });

        setTimeout(() => {
          router.push(callbackUrl);
          router.refresh();
        }, 800);
      }
    } catch (err: unknown) {
      console.error('Sign in error:', err);
      setFormError('Không thể kết nối đến máy chủ xác thực. Vui lòng thử lại sau.');
      setLoading(false);
    }
  };

  return (
    <div className="min-h-screen bg-[#F8F5F0] text-[#1E1B18] flex flex-col justify-between">
      {/* Top Bar */}
      <header className="p-6 max-w-5xl mx-auto w-full flex items-center justify-between">
        <Link
          href="/"
          className="inline-flex items-center gap-2 min-h-[44px] text-sm font-semibold text-[#5C5650] hover:text-[#1E1B18] transition-colors"
        >
          <ArrowLeft className="w-4 h-4" />
          <span>Trở về Trang chủ</span>
        </Link>
      </header>

      {/* Main Container */}
      <main className="flex-1 flex items-center justify-center p-4 sm:p-6">
        <div className="w-full max-w-[540px] bg-white rounded-3xl p-6 sm:p-10 border border-[#1E1B18]/10 shadow-[0_2px_10px_rgba(30,27,24,0.05)]">
          {/* Brand Header */}
          <div className="text-center mb-8">
            <div className="inline-flex items-center justify-center gap-2 mb-2">
              <span className="text-xs font-semibold text-[#C85A32]">
                Tài khoản khách hàng
              </span>
            </div>
            <h1 className="text-2xl sm:text-3xl font-extrabold text-[#1E1B18] tracking-tight">
              Pet Zone
            </h1>
          </div>

          {/* Navigation Tabs */}
          <div className="grid grid-cols-2 bg-[#EFEAE2] p-1 rounded-full mb-8">
            <div className="py-2.5 text-center text-sm font-semibold text-white bg-[#1E1B18] rounded-full cursor-default shadow-sm">
              Đăng nhập
            </div>

            <Link
              href="/auth/register"
              className="py-2.5 text-center text-sm font-semibold text-[#5C5650] hover:text-[#1E1B18] rounded-full transition-colors"
            >
              Đăng ký
            </Link>
          </div>

          {/* Form */}
          <form onSubmit={handleSubmit} className="space-y-5">
            {/* Email Field */}
            <div>
              <label className="block text-sm font-semibold text-[#1E1B18] mb-2">
                Địa chỉ email
              </label>
              <input
                type="email"
                required
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                placeholder="tenban@email.com"
                className="w-full min-h-[44px] px-4 py-3 border border-[#1E1B18]/15 rounded-xl text-sm text-[#1E1B18] placeholder:text-[#5C5650]/60 focus:outline-none focus:border-[#C85A32] bg-[#F8F5F0]/50 transition-colors"
              />
            </div>

            {/* Password Field */}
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
                  className="w-full min-h-[44px] px-4 py-3 pr-11 border border-[#1E1B18]/15 rounded-xl text-sm text-[#1E1B18] placeholder:text-[#5C5650]/60 focus:outline-none focus:border-[#C85A32] bg-[#F8F5F0]/50 transition-colors"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword(!showPassword)}
                  tabIndex={-1}
                  className="absolute right-2 top-1/2 -translate-y-1/2 text-[#5C5650] hover:text-[#1E1B18] transition-colors p-2"
                  title={showPassword ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
                >
                  {showPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                </button>
              </div>
            </div>

            {/* Error Message Box */}
            {formError && (
              <div className="border border-red-200 bg-red-50/70 p-4 text-xs sm:text-sm text-red-600 leading-relaxed rounded-xl">
                {formError}
              </div>
            )}

            {/* Success Message Box */}
            {isSuccess && (
              <div className="border border-emerald-200 bg-emerald-50/70 p-4 text-xs sm:text-sm text-emerald-800 leading-relaxed rounded-xl">
                Đăng nhập thành công! Đang chuyển hướng...
              </div>
            )}

            {/* Remember Me & Forgot Password */}
            <div className="flex items-center justify-between text-xs sm:text-sm pt-1">
              <label className="flex items-center gap-2.5 cursor-pointer select-none text-[#5B5E66]">
                <input
                  type="checkbox"
                  checked={rememberMe}
                  onChange={(e) => setRememberMe(e.target.checked)}
                  className="w-4 h-4 rounded accent-[#111834] cursor-pointer text-[#111834]"
                />
                <span>Ghi nhớ đăng nhập</span>
              </label>

              <Link
                href="/auth/forgot-password"
                className="text-[#5B5E66] hover:text-[#E58A94] font-medium transition-colors"
              >
                Quên mật khẩu?
              </Link>
            </div>

            {/* Cloudflare Turnstile Captcha */}
            <div className="pt-2">
              <TurnstileCaptcha
                ref={turnstileRef}
                onSuccess={(token) => {
                  setCaptchaToken(token);
                  setFormError(null);
                }}
                onExpire={() => setCaptchaToken(null)}
                onError={() => {
                  setCaptchaToken(null);
                  setFormError('Không thể kết nối dịch vụ xác thực Captcha. Vui lòng tải lại trang.');
                }}
              />
            </div>

            {/* Submit Button */}
            <button
              type="submit"
              disabled={loading || isSuccess || !captchaToken}
              className="w-full min-h-[48px] bg-[#C85A32] hover:bg-[#A94724] text-white font-semibold py-3.5 text-sm transition-colors rounded-full disabled:opacity-50 disabled:cursor-not-allowed cursor-pointer mt-4 shadow-sm"
            >
              {loading ? 'Đang đăng nhập...' : 'Đăng nhập'}
            </button>
          </form>

          {/* Footer note */}
          <p className="text-center text-xs text-[#8E919A] mt-8">
            © {new Date().getFullYear()} Pet Zone. Giao thức xác thực an toàn chuẩn OpenID Connect.
          </p>
        </div>
      </main>

      <div className="p-4" />
    </div>
  );
}

export default function SignInPage() {
  return (
    <Suspense
      fallback={
        <div className="min-h-screen bg-white flex items-center justify-center text-stone-400 text-sm">
          Đang tải trang đăng nhập...
        </div>
      }
    >
      <SignInContent />
    </Suspense>
  );
}
