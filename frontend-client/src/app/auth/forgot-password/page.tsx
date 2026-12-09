'use client';

import React, { useState, useRef } from 'react';
import Link from 'next/link';
import { ArrowLeft } from 'lucide-react';
import { authService } from '@/services/authService';
import { TurnstileCaptcha } from '@/components/ui/TurnstileCaptcha';
import type { TurnstileInstance } from '@marsidev/react-turnstile';

export default function ForgotPasswordPage() {
  const [email, setEmail] = useState('');
  const [loading, setLoading] = useState(false);
  const [submitted, setSubmitted] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const [captchaToken, setCaptchaToken] = useState<string | null>(null);
  const turnstileRef = useRef<TurnstileInstance | undefined>(undefined);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!email || !email.includes('@')) {
      setErrorMsg('Vui lòng nhập một địa chỉ email hợp lệ.');
      return;
    }

    if (!captchaToken) {
      setErrorMsg('Vui lòng hoàn thành xác thực bảo mật (Captcha).');
      return;
    }

    setLoading(true);
    setErrorMsg(null);

    try {
      await authService.forgotPassword(email.trim(), captchaToken);
      setSubmitted(true);
    } catch (err: unknown) {
      console.error('[forgot-password] Lỗi gửi yêu cầu:', err);
      turnstileRef.current?.reset();
      setCaptchaToken(null);
      const msg =
        err instanceof Error
          ? err.message
          : 'Không thể gửi yêu cầu đặt lại mật khẩu. Vui lòng kiểm tra lại địa chỉ email hoặc thử lại sau.';
      setErrorMsg(msg);
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="min-h-screen bg-[#FBF9FA] text-[#1D1F24] flex flex-col justify-between">
      {/* Top Bar */}
      <header className="p-6 max-w-5xl mx-auto w-full flex items-center justify-between">
        <Link
          href="/auth/signin"
          className="inline-flex items-center gap-2 text-xs font-semibold text-[#5B5E66] hover:text-[#111834] transition-colors"
        >
          <ArrowLeft className="w-3.5 h-3.5" />
          <span>Quay lại Đăng nhập</span>
        </Link>
      </header>

      {/* Main Container */}
      <main className="flex-1 flex items-center justify-center p-4 sm:p-6">
        <div className="w-full max-w-[540px] bg-white rounded-3xl p-6 sm:p-10 border border-[#111834]/5 shadow-[0_14px_40px_rgba(17,24,52,0.06)]">
          {/* Brand Header */}
          <div className="text-center mb-8">
            <div className="inline-flex items-center justify-center gap-2 mb-2">
              <span className="text-xs font-semibold text-[#E58A94]">
                Khôi phục tài khoản
              </span>
            </div>
            <h1 className="text-2xl sm:text-3xl font-extrabold text-[#111834] tracking-tight">
              Pet Zone
            </h1>
          </div>

          {/* Section Header */}
          <div className="border-b border-[#111834]/10 mb-6 pb-3 relative">
            <h2 className="text-sm font-bold text-[#111834]">
              Quên mật khẩu
            </h2>
            <span className="absolute bottom-0 left-0 w-24 h-[2.5px] bg-[#E58A94] rounded-full" />
          </div>

          {!submitted ? (
            <form onSubmit={handleSubmit} className="space-y-5">
              <p className="text-xs sm:text-sm text-[#5B5E66] leading-relaxed">
                Nhập địa chỉ email đã đăng ký của bạn để nhận liên kết khôi phục mật khẩu.
              </p>

              {/* Email Field */}
              <div>
                <label className="block text-xs font-semibold text-[#1D1F24] mb-2">
                  Địa chỉ email
                </label>
                <input
                  type="email"
                  required
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="info@drakele.com"
                  className="w-full px-4 py-3.5 border border-[#111834]/15 rounded-xl text-sm text-[#1D1F24] placeholder:text-[#8E919A] focus:outline-none focus:border-[#E58A94] transition-colors"
                />
              </div>

              {/* Error Message Box */}
              {errorMsg && (
                <div className="border border-red-200 bg-red-50/70 p-4 text-xs sm:text-sm text-red-600 leading-relaxed rounded-xl">
                  {errorMsg}
                </div>
              )}

              {/* Cloudflare Turnstile Captcha */}
              <div className="pt-2">
                <TurnstileCaptcha
                  ref={turnstileRef}
                  onSuccess={(token) => {
                    setCaptchaToken(token);
                    setErrorMsg(null);
                  }}
                  onExpire={() => setCaptchaToken(null)}
                  onError={() => {
                    setCaptchaToken(null);
                    setErrorMsg('Không thể kết nối dịch vụ xác thực Captcha. Vui lòng tải lại trang.');
                  }}
                />
              </div>

              {/* Submit Button */}
              <button
                type="submit"
                disabled={loading || !captchaToken}
                className="w-full bg-[#111834] hover:bg-[#1c264f] text-white font-semibold py-4 text-xs sm:text-sm transition-colors rounded-full disabled:opacity-50 disabled:cursor-not-allowed cursor-pointer mt-4 shadow-md"
              >
                {loading ? 'Đang gửi yêu cầu...' : 'Gửi liên kết đặt lại mật khẩu'}
              </button>
            </form>
          ) : (
            <div className="space-y-6">
              <div className="border border-emerald-200 bg-emerald-50/70 p-5 text-xs sm:text-sm text-emerald-800 leading-relaxed rounded-xl">
                <p className="font-bold mb-1">Kiểm tra hộp thư của bạn</p>
                <p>
                  Chúng tôi đã gửi hướng dẫn đặt lại mật khẩu đến <strong>{email}</strong>. Vui lòng kiểm tra cả mục Thư rác (Spam) nếu không thấy thư.
                </p>
              </div>

              <div className="flex items-center justify-between text-xs sm:text-sm pt-2">
                <button
                  type="button"
                  onClick={() => setSubmitted(false)}
                  className="text-[#5B5E66] hover:text-[#111834] font-semibold underline cursor-pointer"
                >
                  Gửi lại với email khác
                </button>

                <Link
                  href="/auth/signin"
                  className="text-[#111834] font-bold hover:text-[#E58A94] transition-colors"
                >
                  Đăng nhập ngay
                </Link>
              </div>
            </div>
          )}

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
