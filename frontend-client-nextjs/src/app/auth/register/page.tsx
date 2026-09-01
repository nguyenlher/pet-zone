'use client';

import React, { useState, useRef } from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { ArrowLeft, Eye, EyeOff, Check, X } from 'lucide-react';
import confetti from 'canvas-confetti';
import { authService } from '@/services/authService';
import { TurnstileCaptcha } from '@/components/ui/TurnstileCaptcha';
import type { TurnstileInstance } from '@marsidev/react-turnstile';

export default function RegisterPage() {
  const router = useRouter();

  const [lastName, setLastName] = useState('');
  const [firstName, setFirstName] = useState('');
  const [phoneNumber, setPhoneNumber] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [showConfirmPassword, setShowConfirmPassword] = useState(false);
  const [agreed, setAgreed] = useState(true);

  const [captchaToken, setCaptchaToken] = useState<string | null>(null);
  const turnstileRef = useRef<TurnstileInstance | undefined>(undefined);

  const [submitting, setSubmitting] = useState(false);
  const [errorMsg, setErrorMsg] = useState<{ text: string; emailHighlight?: string } | null>(null);
  const [success, setSuccess] = useState(false);

  // Password confirmation states
  const passwordsMatch = confirmPassword.length > 0 && password === confirmPassword;
  const passwordsMismatch = confirmPassword.length > 0 && password !== confirmPassword;

  const handleRegisterSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);

    if (!agreed) {
      setErrorMsg({ text: 'Vui lòng đồng ý với điều khoản và chính sách bảo mật để tiếp tục.' });
      return;
    }

    if (!lastName.trim() || !firstName.trim()) {
      setErrorMsg({ text: 'Vui lòng nhập đầy đủ họ và tên.' });
      return;
    }

    if (!phoneNumber.trim()) {
      setErrorMsg({ text: 'Vui lòng nhập số điện thoại.' });
      return;
    }

    const cleanPhone = phoneNumber.replace(/\s+/g, '');
    const phoneRegex = /(03|05|07|08|09|01[2|6|8|9])+([0-9]{8})\b/;
    if (!phoneRegex.test(cleanPhone)) {
      setErrorMsg({ text: 'Số điện thoại không hợp lệ (Ví dụ: 0912345678).' });
      return;
    }

    if (!email.trim() || !password || !confirmPassword) {
      setErrorMsg({ text: 'Vui lòng điền đầy đủ các trường thông tin bắt buộc.' });
      return;
    }

    if (password !== confirmPassword) {
      setErrorMsg({ text: 'Mật khẩu và xác nhận mật khẩu không khớp. Vui lòng kiểm tra lại.' });
      return;
    }

    if (password.length < 6) {
      setErrorMsg({ text: 'Mật khẩu phải chứa ít nhất 6 ký tự.' });
      return;
    }

    if (!captchaToken) {
      setErrorMsg({ text: 'Vui lòng hoàn thành xác thực bảo mật (Captcha).' });
      return;
    }

    setSubmitting(true);

    try {
      await authService.register({
        email: email.trim(),
        password,
        firstName: firstName.trim(),
        lastName: lastName.trim(),
        captchaToken,
      });

      setSubmitting(false);
      setSuccess(true);
      confetti({
        particleCount: 60,
        spread: 70,
        origin: { y: 0.6 },
        colors: ['#000000', '#D4F442', '#FF6B4A'],
      });

      setTimeout(() => {
        router.push('/auth/signin');
      }, 1500);
    } catch (err: unknown) {
      setSubmitting(false);
      turnstileRef.current?.reset();
      setCaptchaToken(null);
      const message = err instanceof Error ? err.message : '';
      if (
        message.includes('already in use') ||
        message.includes('already exists') ||
        message.includes('Duplicate') ||
        message.includes('409')
      ) {
        setErrorMsg({
          text: 'Mật khẩu bạn vừa nhập đã được email ',
          emailHighlight: email.trim(),
        });
      } else {
        setErrorMsg({
          text: message || 'Đăng ký tài khoản không thành công. Vui lòng thử lại sau.',
        });
      }
    }
  };

  return (
    <div className="min-h-screen bg-[#FBF9FA] text-[#1D1F24] flex flex-col justify-between">
      {/* Top Bar */}
      <header className="p-6 max-w-5xl mx-auto w-full flex items-center justify-between">
        <Link
          href="/"
          className="inline-flex items-center gap-2 text-xs font-semibold text-[#5B5E66] hover:text-[#111834] transition-colors"
        >
          <ArrowLeft className="w-3.5 h-3.5" />
          <span>Trở về Trang chủ</span>
        </Link>
      </header>

      {/* Main Container */}
      <main className="flex-1 flex items-center justify-center p-4 sm:p-6 py-10">
        <div className="w-full max-w-[540px] bg-white rounded-3xl p-6 sm:p-10 border border-[#111834]/5 shadow-[0_14px_40px_rgba(17,24,52,0.06)]">
          {/* Brand Header */}
          <div className="text-center mb-8">
            <div className="inline-flex items-center justify-center gap-2 mb-2">
              <span className="text-xs font-semibold text-[#E58A94]">
                Tài khoản khách hàng
              </span>
            </div>
            <h1 className="text-2xl sm:text-3xl font-extrabold text-[#111834] tracking-tight">
              Pet Zone
            </h1>
          </div>

          {/* Navigation Tabs */}
          <div className="grid grid-cols-2 bg-[#F4EFF1] p-1 rounded-full mb-8">
            <Link
              href="/auth/signin"
              className="py-2.5 text-center text-xs sm:text-sm font-semibold text-[#5B5E66] hover:text-[#111834] rounded-full transition-colors"
            >
              Đăng nhập
            </Link>

            <div className="py-2.5 text-center text-xs sm:text-sm font-semibold text-white bg-[#111834] rounded-full cursor-default shadow-sm">
              Đăng ký
            </div>
          </div>

          {/* Form */}
          <form onSubmit={handleRegisterSubmit} className="space-y-5">
            {/* 1. HỌ & TÊN (trên cùng) */}
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div>
                <label className="block text-xs font-semibold text-[#1D1F24] mb-2">
                  Họ
                </label>
                <input
                  type="text"
                  required
                  value={lastName}
                  onChange={(e) => setLastName(e.target.value)}
                  placeholder="Nguyễn"
                  className="w-full px-4 py-3.5 border border-[#111834]/15 rounded-xl text-sm text-[#1D1F24] placeholder:text-[#8E919A] focus:outline-none focus:border-[#E58A94] transition-colors"
                />
              </div>

              <div>
                <label className="block text-xs font-semibold text-[#1D1F24] mb-2">
                  Tên
                </label>
                <input
                  type="text"
                  required
                  value={firstName}
                  onChange={(e) => setFirstName(e.target.value)}
                  placeholder="Văn A"
                  className="w-full px-4 py-3.5 border border-[#111834]/15 rounded-xl text-sm text-[#1D1F24] placeholder:text-[#8E919A] focus:outline-none focus:border-[#E58A94] transition-colors"
                />
              </div>
            </div>

            {/* 2. SỐ ĐIỆN THOẠI */}
            <div>
              <label className="block text-xs font-semibold text-[#1D1F24] mb-2">
                Số điện thoại
              </label>
              <input
                type="tel"
                required
                value={phoneNumber}
                onChange={(e) => setPhoneNumber(e.target.value)}
                placeholder="0912 345 678"
                className="w-full px-4 py-3.5 border border-[#111834]/15 rounded-xl text-sm text-[#1D1F24] placeholder:text-[#8E919A] focus:outline-none focus:border-[#E58A94] transition-colors"
              />
            </div>

            {/* 3. ĐỊA CHỈ EMAIL */}
            <div>
              <label className="block text-xs font-semibold text-[#1D1F24] mb-2">
                Địa chỉ email
              </label>
              <input
                type="email"
                required
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="nguyenvana@gmail.com"
                className="w-full px-4 py-3.5 border border-[#111834]/15 rounded-xl text-sm text-[#1D1F24] placeholder:text-[#8E919A] focus:outline-none focus:border-[#E58A94] transition-colors"
              />
            </div>

            {/* 4. MẬT KHẨU & XÁC NHẬN MẬT KHẨU */}
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              {/* Password */}
              <div>
                <div className="flex items-center justify-between mb-2">
                  <label className="block text-xs font-semibold text-[#1D1F24]">
                    Mật khẩu
                  </label>
                </div>
                <div className="relative">
                  <input
                    type={showPassword ? 'text' : 'password'}
                    required
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    placeholder="••••••••••••"
                    className={`w-full px-4 py-3.5 pr-10 border rounded-xl text-sm text-[#1D1F24] placeholder:text-[#8E919A] focus:outline-none transition-colors ${
                      password
                        ? 'bg-[#FEFEDF] border-[#111834]/15 focus:border-[#E58A94]'
                        : 'bg-white border-[#111834]/15 focus:border-[#E58A94]'
                    }`}
                  />
                  <button
                    type="button"
                    onClick={() => setShowPassword(!showPassword)}
                    tabIndex={-1}
                    className="absolute right-3 top-1/2 -translate-y-1/2 text-[#6B6E78] hover:text-[#111834] transition-colors p-1"
                    title={showPassword ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
                  >
                    {showPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                  </button>
                </div>
              </div>

              {/* Confirm Password */}
              <div>
                <div className="flex items-center justify-between mb-2">
                  <label className="block text-xs font-semibold text-[#1D1F24]">
                    Xác nhận mật khẩu
                  </label>
                  {/* Real-time match status indicator */}
                  {passwordsMatch && (
                    <span className="inline-flex items-center gap-1 text-[11px] font-semibold text-emerald-600">
                      <Check className="w-3 h-3" />
                      Khớp
                    </span>
                  )}
                  {passwordsMismatch && (
                    <span className="inline-flex items-center gap-1 text-[11px] font-semibold text-red-600">
                      <X className="w-3 h-3" />
                      Chưa khớp
                    </span>
                  )}
                </div>
                <div className="relative">
                  <input
                    type={showConfirmPassword ? 'text' : 'password'}
                    required
                    value={confirmPassword}
                    onChange={(e) => setConfirmPassword(e.target.value)}
                    placeholder="••••••••••••"
                    className={`w-full px-4 py-3.5 pr-10 border rounded-xl text-sm text-[#1D1F24] placeholder:text-[#8E919A] focus:outline-none transition-colors ${
                      passwordsMismatch
                        ? 'bg-[#FEFEDF] border-red-400 focus:border-red-500'
                        : confirmPassword
                        ? 'bg-[#FEFEDF] border-[#111834]/15 focus:border-[#E58A94]'
                        : 'bg-white border-[#111834]/15 focus:border-[#E58A94]'
                    }`}
                  />
                  <button
                    type="button"
                    onClick={() => setShowConfirmPassword(!showConfirmPassword)}
                    tabIndex={-1}
                    className="absolute right-3 top-1/2 -translate-y-1/2 text-[#6B6E78] hover:text-[#111834] transition-colors p-1"
                    title={showConfirmPassword ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
                  >
                    {showConfirmPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                  </button>
                </div>
              </div>
            </div>

            {/* Error Message Box */}
            {errorMsg && (
              <div className="border border-red-200 bg-red-50/70 p-4 text-xs sm:text-sm text-red-600 leading-relaxed rounded-xl">
                {errorMsg.emailHighlight ? (
                  <span>
                    {errorMsg.text}
                    <span className="text-blue-600 font-medium">{errorMsg.emailHighlight}</span>
                    {' sử dụng. Vui lòng chọn mật khẩu khác.'}
                  </span>
                ) : (
                  errorMsg.text
                )}
              </div>
            )}

            {/* Success Message Box */}
            {success && (
              <div className="border border-emerald-200 bg-emerald-50/70 p-4 text-xs sm:text-sm text-emerald-800 leading-relaxed rounded-xl">
                Đăng ký thành công! Đang chuyển hướng bạn tới trang đăng nhập...
              </div>
            )}

            {/* Terms Checkbox */}
            <div className="pt-1">
              <label className="flex items-center gap-3 cursor-pointer select-none">
                <input
                  type="checkbox"
                  checked={agreed}
                  onChange={(e) => setAgreed(e.target.checked)}
                  className="w-4 h-4 rounded accent-[#111834] cursor-pointer text-[#111834]"
                />
                <span className="text-xs sm:text-sm text-[#5B5E66] font-medium">
                  Tôi đồng ý với điều khoản và chính sách bảo mật.
                </span>
              </label>
            </div>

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
                  setErrorMsg({ text: 'Không thể kết nối dịch vụ xác thực Captcha. Vui lòng tải lại trang.' });
                }}
              />
            </div>

            {/* Submit Button */}
            <button
              type="submit"
              disabled={submitting || success || !captchaToken}
              className="w-full bg-[#111834] hover:bg-[#1c264f] text-white font-semibold py-4 text-xs sm:text-sm transition-colors rounded-full disabled:opacity-50 disabled:cursor-not-allowed cursor-pointer mt-4 shadow-md"
            >
              {submitting ? 'Đang tạo tài khoản...' : 'Tạo tài khoản'}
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
