'use client';

import React, { useState, useEffect } from 'react';
import Link from 'next/link';
import Image from 'next/image';
import { useRouter } from 'next/navigation';
import { useCart } from '@/context/CartContext';
import { createOrder, getOrderById } from '@/services/orderService';
import { ShippingDetail, CreateOrderPayload } from '@/types';
import {
  ShoppingBag,
  Info,
  AlertCircle,
  Banknote,
  CreditCard,
  QrCode,
  ArrowRight,
  User,
  Phone,
  MapPin,
  Building2,
  Check,
  Truck,
  ShieldCheck,
  RotateCcw,
  ChevronRight,
  AlertTriangle,
  Package,
  ExternalLink,
} from 'lucide-react';

interface CheckoutClientViewProps {
  initialUser?: {
    name?: string | null;
    phone?: string | null;
    address?: string | null;
    city?: string | null;
  } | null;
  accessToken?: string | null;
}

const VIETNAM_CITIES = [
  'An Giang',
  'Bắc Ninh',
  'Cà Mau',
  'Cao Bằng',
  'Cần Thơ',
  'Đà Nẵng',
  'Đắk Lắk',
  'Điện Biên',
  'Đồng Nai',
  'Đồng Tháp',
  'Gia Lai',
  'Hà Nội',
  'Hà Tĩnh',
  'Hải Phòng',
  'Hồ Chí Minh',
  'Hưng Yên',
  'Huế',
  'Khánh Hòa',
  'Lai Châu',
  'Lạng Sơn',
  'Lào Cai',
  'Lâm Đồng',
  'Nghệ An',
  'Ninh Bình',
  'Phú Thọ',
  'Quảng Ngãi',
  'Quảng Ninh',
  'Quảng Trị',
  'Sơn La',
  'Tây Ninh',
  'Thái Nguyên',
  'Thanh Hóa',
  'Tuyên Quang',
  'Vĩnh Long',
];

export default function CheckoutClientView({ initialUser, accessToken }: CheckoutClientViewProps) {
  const router = useRouter();
  const { cart, subtotal, clearCart, restoreCart } = useCart();

  const [formData, setFormData] = useState<ShippingDetail>({
    name: initialUser?.name || '',
    phone: initialUser?.phone || '',
    address: initialUser?.address || '',
    city: initialUser?.city || 'Hồ Chí Minh',
    paymentMethod: 'COD',
  });

  const [errors, setErrors] = useState<Record<string, string>>({});
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [hasBackup, setHasBackup] = useState(false);
  const [vnpayModalData, setVnpayModalData] = useState<{
    orderId: string;
    paymentUrl: string;
    totalAmount: number;
    phone: string;
  } | null>(null);
  const [sepayModalData, setSepayModalData] = useState<{
    orderId: string;
    paymentUrl: string;
    totalAmount: number;
    transferContent: string;
  } | null>(null);

  // Poll order status while SePay VietQR modal is open
  useEffect(() => {
    if (!sepayModalData) return;

    const timer = setInterval(async () => {
      try {
        const latest = await getOrderById(sepayModalData.orderId, accessToken || undefined);
        if (latest.orderStatus && latest.orderStatus !== 'PENDING_PAYMENT') {
          clearInterval(timer);
          clearCart();
          router.push(`/order/${sepayModalData.orderId}`);
        }
      } catch {
        // Ignore transient polling errors
      }
    }, 3000);

    return () => clearInterval(timer);
  }, [sepayModalData, accessToken, router]);

  // Check for backup cart on mount
  useEffect(() => {
    try {
      const backup = localStorage.getItem('petzone_cart_backup');
      if (backup && JSON.parse(backup).length > 0) {
        setHasBackup(true);
      }
    } catch {
      // Ignore
    }
  }, []);

  const handleRestoreCart = () => {
    try {
      const backup = localStorage.getItem('petzone_cart_backup');
      if (backup) {
        restoreCart(JSON.parse(backup));
        localStorage.removeItem('petzone_cart_backup');
        setHasBackup(false);
      }
    } catch {
      // Ignore
    }
  };

  // Auto-fill form when initialUser updates
  useEffect(() => {
    if (initialUser) {
      setFormData((prev) => ({
        ...prev,
        name: prev.name || initialUser.name || '',
        phone: prev.phone || initialUser.phone || '',
        address: prev.address || initialUser.address || '',
        city: prev.city || initialUser.city || 'Hồ Chí Minh',
      }));
    }
  }, [initialUser]);

  const FREE_SHIPPING_THRESHOLD = 500000;
  const shippingFee = subtotal >= FREE_SHIPPING_THRESHOLD || subtotal === 0 ? 0 : 30000;
  const totalAmount = subtotal + shippingFee;
  const progressPercent = Math.min(100, (subtotal / FREE_SHIPPING_THRESHOLD) * 100);
  const remainingForFreeShipping = Math.max(0, FREE_SHIPPING_THRESHOLD - subtotal);

  const validate = (): boolean => {
    const errs: Record<string, string> = {};
    if (!formData.name.trim()) {
      errs.name = 'Vui lòng nhập họ và tên người nhận';
    }
    const phoneTrimmed = formData.phone.trim();
    if (!phoneTrimmed) {
      errs.phone = 'Vui lòng nhập số điện thoại nhận hàng';
    } else if (!/^(0|\+84)[3|5|7|8|9][0-9]{8}$/.test(phoneTrimmed)) {
      errs.phone = 'Số điện thoại không hợp lệ (gồm 10 số, ví dụ 0912345678)';
    }
    if (!formData.address.trim()) {
      errs.address = 'Vui lòng nhập địa chỉ nhận hàng chi tiết';
    }
    if (!formData.city.trim()) {
      errs.city = 'Vui lòng chọn hoặc nhập Tỉnh/Thành phố';
    }
    setErrors(errs);
    return Object.keys(errs).length === 0;
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setSubmitError(null);

    if (cart.length === 0) {
      setSubmitError('Giỏ hàng của bạn đang trống!');
      return;
    }

    if (!validate()) {
      return;
    }

    setIsSubmitting(true);

    try {
      const payload: CreateOrderPayload = {
        items: cart.map((item) => ({
          itemType: item.product.categorySlug === 'thu-cung' ? 'PET' : 'PRODUCT',
          itemId: item.product.id,
          quantity: item.quantity,
        })),
        shipping: {
          name: formData.name.trim(),
          phone: formData.phone.trim(),
          address: formData.address.trim(),
          city: formData.city.trim(),
          paymentMethod: formData.paymentMethod,
        },
      };

      const order = await createOrder(payload, accessToken || undefined);

      if (formData.paymentMethod === 'VNPAY' && order.paymentUrl) {
        // Backup cart & record pending order so user NEVER loses their data
        try {
          localStorage.setItem('petzone_cart_backup', JSON.stringify(cart));
          sessionStorage.setItem(
            'pending_vnpay_order',
            JSON.stringify({
              orderId: order.orderId,
              phone: formData.phone.trim(),
              totalAmount: order.totalAmount,
              paymentUrl: order.paymentUrl,
              createdAt: new Date().toISOString(),
            })
          );
        } catch {
          // Ignore
        }

        setIsSubmitting(false);
        setVnpayModalData({
          orderId: order.orderId,
          paymentUrl: order.paymentUrl,
          totalAmount: order.totalAmount,
          phone: formData.phone.trim(),
        });
      } else if (formData.paymentMethod === 'SEPAY' && order.paymentUrl) {
        setIsSubmitting(false);
        const transferContent = `PZ${order.orderId.replace(/-/g, '').slice(0, 8).toUpperCase()}`;
        setSepayModalData({
          orderId: order.orderId,
          paymentUrl: order.paymentUrl,
          totalAmount: order.totalAmount,
          transferContent,
        });
      } else {
        clearCart();
        router.push(`/order/${order.orderId}`);
      }
    } catch (err: any) {
      console.error('Checkout error:', err);
      setSubmitError(err?.message || 'Có lỗi xảy ra khi tạo đơn hàng. Vui lòng thử lại!');
      setIsSubmitting(false);
    }
  };

  if (cart.length === 0) {
    return (
      <div className="max-w-xl mx-auto px-4 py-20 text-center">
        <div className="w-16 h-16 mx-auto mb-6 rounded-2xl bg-[#EFEAE2] flex items-center justify-center text-[#C85A32]">
          <ShoppingBag className="w-7 h-7" />
        </div>
        <span className="text-sm font-semibold text-[#C85A32] mb-2 block">
          Giỏ hàng trống
        </span>
        <h1 className="text-2xl md:text-3xl font-extrabold text-[#1E1B18] mb-3">
          Bạn chưa chọn sản phẩm nào
        </h1>
        <p className="text-[#5C5650] text-sm mb-8 leading-relaxed max-w-md mx-auto">
          Khám phá các bé thú cưng thuần chủng, thức ăn dinh dưỡng và phụ kiện để bắt đầu đơn hàng.
        </p>
        <div className="flex flex-col sm:flex-row items-center justify-center gap-3">
          {hasBackup && (
            <button
              type="button"
              onClick={handleRestoreCart}
              className="inline-flex items-center justify-center gap-2 min-h-[44px] px-6 py-3 bg-[#1E1B18] hover:bg-[#332E29] text-white font-semibold text-sm transition-colors rounded-full cursor-pointer shadow-sm"
            >
              <RotateCcw className="w-4 h-4 text-white" />
              <span>Khôi phục giỏ hàng gần nhất</span>
            </button>
          )}
          <Link
            href="/category/all"
            className="inline-flex items-center justify-center gap-2 min-h-[44px] px-6 py-3 border border-[#1E1B18]/15 bg-white hover:bg-[#EFEAE2]/50 text-[#1E1B18] font-semibold text-sm transition-colors rounded-full cursor-pointer"
          >
            <span>Khám phá cửa hàng</span>
            <ArrowRight className="w-4 h-4 text-[#C85A32]" />
          </Link>
        </div>
      </div>
    );
  }

  return (
    <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
      {/* Checkout Stepper Header */}
      <div className="mb-8">
        <div className="flex items-center gap-2 text-sm text-[#5C5650] mb-3">
          <Link href="/" className="hover:text-[#1E1B18] transition-colors">
            Trang chủ
          </Link>
          <ChevronRight className="w-3.5 h-3.5" />
          <span className="text-[#1E1B18] font-semibold">Thanh toán</span>
        </div>

        <div className="flex flex-col md:flex-row md:items-end justify-between gap-4 pb-6 border-b border-[#1E1B18]/10">
          <div>
            <h1 className="text-2xl sm:text-3xl md:text-4xl font-extrabold text-[#1E1B18] tracking-tight">
              Xác nhận &amp; đặt hàng
            </h1>
            <p className="text-sm text-[#5C5650] mt-1">
              Kiểm tra đơn hàng và hoàn tất thông tin nhận hàng an toàn
            </p>
          </div>

          {/* Stepper pills */}
          <div className="flex flex-wrap items-center gap-2 text-xs font-semibold">
            <div className="flex items-center gap-1.5 px-3 py-1.5 border border-[#2F6B4F]/25 bg-[#2F6B4F]/10 text-[#2F6B4F] rounded-full">
              <Check className="w-3.5 h-3.5" />
              <span>1. Giỏ hàng</span>
            </div>
            <span className="text-[#5C5650]/40">―</span>
            <div className="flex items-center gap-1.5 px-3.5 py-1.5 bg-[#1E1B18] text-white rounded-full">
              <span>2. Giao hàng &amp; thanh toán</span>
            </div>
            <span className="text-[#5C5650]/40">―</span>
            <div className="flex items-center gap-1.5 px-3 py-1.5 border border-[#1E1B18]/15 bg-white text-[#5C5650] rounded-full">
              <span>3. Hoàn tất</span>
            </div>
          </div>
        </div>
      </div>

      {/* Guest Notice Banner */}
      {!accessToken && (
        <div className="mb-8 p-5 border border-[#1E1B18]/10 bg-white text-[#1E1B18] flex flex-col sm:flex-row sm:items-center justify-between gap-4 rounded-2xl shadow-[0_2px_10px_rgba(30,27,24,0.04)]">
          <div>
            <h3 className="font-bold text-sm text-[#1E1B18] mb-1">
              Đặt hàng không cần đăng nhập
            </h3>
            <p className="text-sm text-[#5C5650]">
              Đăng nhập để tự động điền địa chỉ đã lưu và dễ dàng theo dõi hành trình đơn hàng.
            </p>
          </div>
          <Link
            href="/auth/signin?callbackUrl=/checkout"
            className="whitespace-nowrap inline-flex items-center justify-center min-h-[44px] px-5 py-2.5 bg-[#1E1B18] hover:bg-[#332E29] text-white text-sm font-semibold transition-colors rounded-full self-start sm:self-auto cursor-pointer"
          >
            Đăng nhập ngay
          </Link>
        </div>
      )}

      {submitError && (
        <div className="mb-6 p-4 rounded-xl bg-red-50 border border-red-200 text-red-800 text-sm flex items-center gap-3">
          <AlertCircle className="w-5 h-5 text-red-600 shrink-0" />
          <span className="font-medium">{submitError}</span>
        </div>
      )}

      <form onSubmit={handleSubmit}>
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
          {/* Left Column: Delivery Form & Payment Choice */}
          <div className="lg:col-span-7 space-y-6">
            {/* 1. Delivery Details */}
            <div className="bg-white rounded-2xl border border-[#1E1B18]/10 shadow-[0_2px_10px_rgba(30,27,24,0.04)] p-6 sm:p-8 space-y-6">
              <div className="flex items-center gap-3 pb-4 border-b border-[#1E1B18]/10">
                <div className="w-7 h-7 rounded-full bg-[#1E1B18] text-white font-bold flex items-center justify-center text-xs">
                  1
                </div>
                <div>
                  <h2 className="text-base font-bold text-[#1E1B18]">
                    Thông tin nhận hàng
                  </h2>
                  <p className="text-sm text-[#5C5650]">
                    Địa chỉ và số điện thoại liên hệ nhận hàng
                  </p>
                </div>
              </div>

              <div className="space-y-4">
                {/* Full name */}
                <div>
                  <label className="block text-sm font-semibold text-[#1E1B18] mb-1.5">
                    Họ và tên người nhận <span className="text-[#C85A32]">*</span>
                  </label>
                  <div className="relative">
                    <div className="absolute inset-y-0 left-0 pl-3.5 flex items-center pointer-events-none text-[#5C5650]">
                      <User className="w-4 h-4" />
                    </div>
                    <input
                      type="text"
                      required
                      value={formData.name}
                      onChange={(e) => {
                        setFormData({ ...formData, name: e.target.value });
                        if (errors.name) setErrors({ ...errors, name: '' });
                      }}
                      placeholder="Ví dụ: Nguyễn Minh Anh"
                      className={`w-full min-h-[44px] pl-10 pr-4 py-2.5 rounded-xl border ${
                        errors.name
                          ? 'border-red-500 bg-red-50/30'
                          : 'border-[#1E1B18]/15 focus:border-[#C85A32] bg-[#F8F5F0]/50'
                      } text-sm text-[#1E1B18] placeholder:text-[#5C5650]/60 transition-colors focus:outline-none`}
                    />
                  </div>
                  {errors.name && <p className="mt-1.5 text-xs text-red-600 font-medium">{errors.name}</p>}
                </div>

                {/* Phone */}
                <div>
                  <label className="block text-sm font-semibold text-[#1E1B18] mb-1.5">
                    Số điện thoại liên hệ <span className="text-[#C85A32]">*</span>
                  </label>
                  <div className="relative">
                    <div className="absolute inset-y-0 left-0 pl-3.5 flex items-center pointer-events-none text-[#5C5650]">
                      <Phone className="w-4 h-4" />
                    </div>
                    <input
                      type="tel"
                      required
                      value={formData.phone}
                      onChange={(e) => {
                        setFormData({ ...formData, phone: e.target.value });
                        if (errors.phone) setErrors({ ...errors, phone: '' });
                      }}
                      placeholder="Ví dụ: 0907318993"
                      className={`w-full min-h-[44px] pl-10 pr-4 py-2.5 rounded-xl border ${
                        errors.phone
                          ? 'border-red-500 bg-red-50/30'
                          : 'border-[#1E1B18]/15 focus:border-[#C85A32] bg-[#F8F5F0]/50'
                      } text-sm text-[#1E1B18] placeholder:text-[#5C5650]/60 transition-colors focus:outline-none`}
                    />
                  </div>
                  {errors.phone ? (
                    <p className="mt-1.5 text-xs text-red-600 font-medium">{errors.phone}</p>
                  ) : (
                    <p className="mt-1.5 text-xs text-[#5C5650]">
                      Số điện thoại dùng để giao hàng và tra cứu đơn hàng.
                    </p>
                  )}
                </div>

                {/* City & Address */}
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                  <div>
                    <label className="block text-sm font-semibold text-[#1E1B18] mb-1.5">
                      Tỉnh / Thành phố <span className="text-[#C85A32]">*</span>
                    </label>
                    <div className="relative">
                      <div className="absolute inset-y-0 left-0 pl-3.5 flex items-center pointer-events-none text-[#5C5650]">
                        <Building2 className="w-4 h-4" />
                      </div>
                      <select
                        value={formData.city}
                        onChange={(e) => {
                          setFormData({ ...formData, city: e.target.value });
                          if (errors.city) setErrors({ ...errors, city: '' });
                        }}
                        className="w-full min-h-[44px] pl-10 pr-4 py-2.5 rounded-xl border border-[#1E1B18]/15 focus:border-[#C85A32] bg-[#F8F5F0]/50 text-sm text-[#1E1B18] transition-colors appearance-none cursor-pointer focus:outline-none"
                      >
                        {VIETNAM_CITIES.map((city) => (
                          <option key={city} value={city}>
                            {city}
                          </option>
                        ))}
                      </select>
                    </div>
                  </div>

                  <div>
                    <label className="block text-sm font-semibold text-[#1E1B18] mb-1.5">
                      Địa chỉ cụ thể <span className="text-[#C85A32]">*</span>
                    </label>
                    <div className="relative">
                      <div className="absolute inset-y-0 left-0 pl-3.5 flex items-center pointer-events-none text-[#5C5650]">
                        <MapPin className="w-4 h-4" />
                      </div>
                      <input
                        type="text"
                        required
                        value={formData.address}
                        onChange={(e) => {
                          setFormData({ ...formData, address: e.target.value });
                          if (errors.address) setErrors({ ...errors, address: '' });
                        }}
                        placeholder="Số nhà, tên đường, phường/xã"
                        className={`w-full min-h-[44px] pl-10 pr-4 py-2.5 rounded-xl border ${
                          errors.address
                            ? 'border-red-500 bg-red-50/30'
                            : 'border-[#1E1B18]/15 focus:border-[#C85A32] bg-[#F8F5F0]/50'
                        } text-sm text-[#1E1B18] placeholder:text-[#5C5650]/60 transition-colors focus:outline-none`}
                      />
                    </div>
                    {errors.address && (
                      <p className="mt-1.5 text-xs text-red-600 font-medium">{errors.address}</p>
                    )}
                  </div>
                </div>
              </div>
            </div>

            {/* 2. Payment Method */}
            <div className="bg-white rounded-2xl border border-[#1E1B18]/10 shadow-[0_2px_10px_rgba(30,27,24,0.04)] p-6 sm:p-8 space-y-5">
              <div className="flex items-center gap-3 pb-4 border-b border-[#1E1B18]/10">
                <div className="w-7 h-7 rounded-full bg-[#1E1B18] text-white font-bold flex items-center justify-center text-xs">
                  2
                </div>
                <div>
                  <h2 className="text-base font-bold text-[#1E1B18]">
                    Phương thức thanh toán
                  </h2>
                  <p className="text-sm text-[#5C5650]">
                    Lựa chọn phương thức thanh toán an toàn
                  </p>
                </div>
              </div>

              <div className="space-y-3">
                {[
                  {
                    id: 'COD' as const,
                    title: 'Thanh toán khi nhận hàng (COD)',
                    description: 'Kiểm tra hàng khi nhận và thanh toán tiền mặt trực tiếp cho đơn vị vận chuyển.',
                    badge: (
                      <div className="w-12 h-12 rounded-xl border border-[#2F6B4F]/25 bg-[#2F6B4F]/10 flex flex-col items-center justify-center text-[#2F6B4F] shrink-0">
                        <Banknote className="w-5 h-5" />
                        <span className="text-[9px] font-extrabold leading-none mt-0.5">COD</span>
                      </div>
                    ),
                  },
                  {
                    id: 'VNPAY' as const,
                    title: 'Cổng thanh toán điện tử VNPay',
                    description: 'Hỗ trợ quét mã VNPay-QR, thẻ ATM nội địa và thẻ quốc tế Visa / Mastercard.',
                    badge: (
                      <div className="w-12 h-12 rounded-xl border border-[#005BAA]/20 bg-[#005BAA]/10 flex flex-col items-center justify-center text-[#005BAA] shrink-0">
                        <CreditCard className="w-5 h-5" />
                        <span className="text-[9px] font-extrabold leading-none mt-0.5">VNPAY</span>
                      </div>
                    ),
                  },
                  {
                    id: 'SEPAY' as const,
                    title: 'Chuyển khoản VietQR (SePay)',
                    description: 'Quét mã QR ngân hàng, tự động đối soát và xác nhận đơn hàng tức thì 24/7.',
                    badge: (
                      <div className="w-12 h-12 rounded-xl border border-[#C85A32]/25 bg-[#C85A32]/10 flex flex-col items-center justify-center text-[#C85A32] shrink-0">
                        <QrCode className="w-5 h-5" />
                        <span className="text-[9px] font-extrabold leading-none mt-0.5">VietQR</span>
                      </div>
                    ),
                  },
                ].map((option) => {
                  const isSelected = formData.paymentMethod === option.id;
                  return (
                    <label
                      key={option.id}
                      className={`flex items-center gap-3.5 p-4 rounded-xl border cursor-pointer transition-colors ${
                        isSelected
                          ? 'border-[#C85A32] bg-[#C85A32]/5'
                          : 'border-[#1E1B18]/10 hover:border-[#1E1B18]/30 bg-white'
                      }`}
                    >
                      <input
                        type="radio"
                        name="paymentMethod"
                        value={option.id}
                        checked={isSelected}
                        onChange={() => setFormData({ ...formData, paymentMethod: option.id })}
                        className="w-4 h-4 accent-[#C85A32] cursor-pointer shrink-0"
                      />
                      {option.badge}
                      <div className="flex-1 min-w-0">
                        <span className="font-bold text-[#1E1B18] text-sm block">
                          {option.title}
                        </span>
                        <p className="text-xs sm:text-sm text-[#5C5650] mt-0.5 leading-relaxed">
                          {option.description}
                        </p>
                      </div>
                    </label>
                  );
                })}
              </div>
            </div>
          </div>

          {/* Right Column: Order Summary (Sticky) */}
          <div className="lg:col-span-5 space-y-6">
            <div className="bg-white rounded-2xl border border-[#1E1B18]/10 shadow-[0_2px_10px_rgba(30,27,24,0.04)] p-6 sticky top-24 space-y-5">
              <div className="flex items-center justify-between pb-3 border-b border-[#1E1B18]/10">
                <h3 className="font-bold text-[#1E1B18] text-base">
                  Tóm tắt đơn hàng
                </h3>
                <span className="text-xs font-semibold px-2.5 py-1 rounded-full bg-[#EFEAE2] text-[#1E1B18]">
                  {cart.length} món
                </span>
              </div>

              {/* Free Shipping Progress Indicator */}
              <div className="p-3.5 bg-[#F8F5F0] border border-[#1E1B18]/10 text-xs rounded-xl">
                <div className="flex items-center justify-between text-[#5C5650] mb-2">
                  <span className="flex items-center gap-1.5 text-xs">
                    <Truck className="w-3.5 h-3.5 text-[#1E1B18]" />
                    {remainingForFreeShipping > 0 ? (
                      <span>
                        Mua thêm <strong className="text-[#1E1B18]">{remainingForFreeShipping.toLocaleString('vi-VN')} đ</strong> để Freeship
                      </span>
                    ) : (
                      <span className="text-[#2F6B4F] font-bold">
                        Đủ điều kiện Miễn phí vận chuyển
                      </span>
                    )}
                  </span>
                  <span className="font-mono text-xs text-[#5C5650]">{Math.round(progressPercent)}%</span>
                </div>
                <div className="w-full h-1.5 bg-white rounded-full overflow-hidden">
                  <div
                    className="h-full bg-[#2F6B4F] rounded-full transition-all duration-300"
                    style={{ width: `${progressPercent}%` }}
                  />
                </div>
              </div>

              {/* Product items list */}
              <div className="max-h-72 overflow-y-auto divide-y divide-[#1E1B18]/10 pr-1 space-y-3">
                {cart.map((item) => (
                  <div key={item.product.id} className="pt-3 first:pt-0 flex items-center gap-3">
                    <div className="relative w-14 h-14 rounded-xl overflow-hidden bg-[#EFEAE2] shrink-0 border border-[#1E1B18]/10">
                      <Image
                        src={item.product.image || '/placeholder-pet.png'}
                        alt={item.product.name}
                        fill
                        className="object-cover"
                        sizes="56px"
                      />
                      <span className="absolute bottom-0 right-0 bg-[#1E1B18] text-white text-[10px] font-bold px-1.5 py-0.5 rounded-tl-lg">
                        x{item.quantity}
                      </span>
                    </div>
                    <div className="flex-1 min-w-0">
                      <h4 className="text-sm font-bold text-[#1E1B18] truncate">
                        {item.product.name}
                      </h4>
                      {item.selectedColor && (
                        <p className="text-xs text-[#5C5650]">Màu: {item.selectedColor}</p>
                      )}
                      <p className="text-xs text-[#5C5650] mt-0.5">
                        {item.product.price.toLocaleString('vi-VN')} đ
                      </p>
                    </div>
                    <div className="text-right">
                      <span className="text-sm font-bold text-[#1E1B18]">
                        {(item.product.price * item.quantity).toLocaleString('vi-VN')} đ
                      </span>
                    </div>
                  </div>
                ))}
              </div>
              {/* Price Calculation breakdown */}
              <div className="pt-4 border-t border-[#1E1B18]/10 space-y-2.5 text-sm">
                <div className="flex justify-between text-[#5C5650]">
                  <span>Tạm tính tiền hàng</span>
                  <span className="font-semibold text-[#1E1B18]">
                    {subtotal.toLocaleString('vi-VN')} đ
                  </span>
                </div>

                <div className="flex justify-between text-[#5C5650]">
                  <span>Phí giao hàng</span>
                  <span>
                    {shippingFee === 0 ? (
                      <span className="text-[#2F6B4F] font-bold">Miễn phí</span>
                    ) : (
                      <span className="font-semibold text-[#1E1B18]">
                        {shippingFee.toLocaleString('vi-VN')} đ
                      </span>
                    )}
                  </span>
                </div>

                <div className="flex justify-between items-baseline pt-3 border-t border-[#1E1B18]/10">
                  <span className="text-sm font-bold text-[#1E1B18]">Tổng thanh toán</span>
                  <span className="text-xl font-extrabold text-[#1E1B18]">
                    {totalAmount.toLocaleString('vi-VN')}{' '}
                    <span className="text-sm font-bold text-[#5C5650]">đ</span>
                  </span>
                </div>
              </div>

              {/* Submit CTA */}
              <button
                type="submit"
                disabled={isSubmitting}
                className="w-full min-h-[48px] py-3.5 bg-[#C85A32] hover:bg-[#A94724] text-white font-semibold text-sm flex items-center justify-center gap-2 transition-colors cursor-pointer disabled:opacity-60 disabled:cursor-not-allowed rounded-full shadow-sm"
              >
                {isSubmitting ? (
                  <>
                    <div className="w-4 h-4 border-2 border-white border-t-transparent animate-spin rounded-full" />
                    <span>Đang xử lý đơn hàng...</span>
                  </>
                ) : (
                  <>
                    <span>
                      {formData.paymentMethod === 'VNPAY'
                        ? 'Tiến hành thanh toán VNPay'
                        : formData.paymentMethod === 'SEPAY'
                          ? 'Thanh toán qua VietQR (SePay)'
                          : 'Hoàn tất đặt hàng (COD)'}
                    </span>
                    <ArrowRight className="w-4 h-4 text-white" />
                  </>
                )}
              </button>

              {/* Trust Guarantees */}
              <div className="pt-4 border-t border-[#1E1B18]/10 grid grid-cols-3 gap-2 text-center text-xs text-[#5C5650] font-medium">
                <div className="flex flex-col items-center gap-1.5">
                  <ShieldCheck className="w-4 h-4 text-[#2F6B4F]" />
                  <span>Kiểm định rõ ràng</span>
                </div>
                <div className="flex flex-col items-center gap-1.5">
                  <RotateCcw className="w-4 h-4 text-[#2F6B4F]" />
                  <span>Đổi trả 7 ngày</span>
                </div>
                <div className="flex flex-col items-center gap-1.5">
                  <Truck className="w-4 h-4 text-[#2F6B4F]" />
                  <span>Đóng gói an toàn</span>
                </div>
              </div>
            </div>
          </div>
        </div>
      </form>

      {/* VNPay Redirect & Safety Fallback Modal */}
      {vnpayModalData && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-[#1E1B18]/60 backdrop-blur-sm">
          <div className="bg-white rounded-3xl border border-[#1E1B18]/10 shadow-[0_20px_48px_rgba(30,27,24,0.14)] max-w-lg w-full p-6 sm:p-8 space-y-4 text-center relative">
            <div className="w-12 h-12 mx-auto rounded-2xl bg-[#EFEAE2] text-[#1E1B18] flex items-center justify-center">
              <CreditCard className="w-5 h-5" />
            </div>

            <div>
              <span className="text-xs font-semibold px-3 py-1 rounded-full bg-[#EFEAE2] text-[#1E1B18] inline-block mb-2">
                Cổng thanh toán VNPay
              </span>
              <h3 className="text-lg font-bold text-[#1E1B18]">
                Đơn hàng đã được khởi tạo
              </h3>
              <p className="text-[#5C5650] text-sm mt-1 leading-relaxed">
                Mã đơn: <span className="font-mono font-bold text-[#1E1B18]">#{vnpayModalData.orderId.slice(0, 8)}</span> • Số tiền: <span className="font-extrabold text-[#1E1B18]">{vnpayModalData.totalAmount.toLocaleString('vi-VN')} đ</span>
              </p>
            </div>

            {/* Sandbox Notice Box */}
            <div className="p-4 rounded-xl bg-[#F8F5F0] border border-[#1E1B18]/10 text-left text-xs text-[#5C5650] space-y-1.5">
              <div className="flex items-center gap-1.5 font-bold text-[#1E1B18] text-xs">
                <AlertTriangle className="w-4 h-4 text-[#C85A32] shrink-0" />
                <span>Lưu ý về Cổng thử nghiệm (VNPay Sandbox)</span>
              </div>
              <p className="leading-relaxed">
                Nếu cổng VNPay Sandbox hiển thị <strong>&quot;Website này chưa được phê duyệt&quot; (Mã lỗi 71)</strong>, đây là do tài khoản đối tác thử nghiệm đang chờ VNPay kích hoạt.
              </p>
              <p className="leading-relaxed">
                Đơn hàng của bạn đã được lưu an toàn với số điện thoại <strong>{vnpayModalData.phone}</strong>. Bạn có thể chọn <strong>&quot;Xem đơn hàng (Thanh toán COD)&quot;</strong> để thanh toán khi nhận.
              </p>
            </div>

            <div className="space-y-2.5 pt-1">
              <a
                href={vnpayModalData.paymentUrl}
                onClick={() => {
                  clearCart();
                }}
                className="w-full min-h-[44px] py-3 px-6 bg-[#C85A32] hover:bg-[#A94724] text-white font-semibold text-sm transition-colors flex items-center justify-center gap-2 rounded-full cursor-pointer"
              >
                <span>Mở cổng thanh toán VNPay</span>
                <ExternalLink className="w-4 h-4" />
              </a>

              <button
                type="button"
                onClick={() => {
                  clearCart();
                  router.push(`/order/${vnpayModalData.orderId}`);
                }}
                className="w-full min-h-[44px] py-3 px-6 border border-[#1E1B18]/15 hover:border-[#1E1B18]/40 text-[#1E1B18] font-semibold text-sm transition-colors flex items-center justify-center gap-2 rounded-full cursor-pointer"
              >
                <Package className="w-4 h-4" />
                <span>Xem đơn hàng (Thanh toán COD)</span>
              </button>

              <button
                type="button"
                onClick={() => setVnpayModalData(null)}
                className="w-full min-h-[44px] py-2 text-[#5C5650] hover:text-[#1E1B18] font-semibold text-xs transition-colors cursor-pointer"
              >
                Đóng và giữ lại giỏ hàng
              </button>
            </div>
          </div>
        </div>
      )}
      {/* SePay VietQR Modal */}
      {sepayModalData && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-[#1E1B18]/60 backdrop-blur-sm">
          <div className="bg-white rounded-3xl border border-[#1E1B18]/10 shadow-[0_20px_48px_rgba(30,27,24,0.14)] max-w-md w-full p-6 sm:p-8 space-y-4 text-center relative">
            <div>
              <span className="text-xs font-semibold px-3 py-1 rounded-full bg-[#EFEAE2] text-[#1E1B18] inline-block mb-2">
                Thanh toán VietQR — SePay
              </span>
              <h3 className="text-lg font-bold text-[#1E1B18]">
                Quét mã QR để thanh toán
              </h3>
              <p className="text-[#5C5650] text-sm mt-1 leading-relaxed">
                Mã đơn: <span className="font-mono font-bold text-[#1E1B18]">#{sepayModalData.orderId.slice(0, 8)}</span> • Số tiền:{' '}
                <span className="font-extrabold text-[#1E1B18]">{sepayModalData.totalAmount.toLocaleString('vi-VN')} đ</span>
              </p>
            </div>

            <div className="p-4 rounded-2xl border border-[#1E1B18]/10 bg-[#F8F5F0] flex flex-col items-center justify-center">
              {/* eslint-disable-next-line @next/next/no-img-element */}
              <img
                src={sepayModalData.paymentUrl}
                alt="SePay VietQR"
                className="w-60 h-60 object-contain bg-white rounded-xl border border-[#1E1B18]/10 p-2"
              />
              <p className="text-xs text-[#5C5650] mt-3 font-mono">
                Nội dung CK: <strong className="text-[#1E1B18] select-all">{sepayModalData.transferContent}</strong>
              </p>
            </div>

            <div className="flex items-center justify-center gap-2 text-xs text-[#5C5650]">
              <div className="w-3.5 h-3.5 border-2 border-[#C85A32] border-t-transparent animate-spin rounded-full" />
              <span>Đang chờ xác nhận giao dịch tự động...</span>
            </div>

            <div className="space-y-2 pt-1">
              <button
                type="button"
                onClick={() => {
                  clearCart();
                  router.push(`/order/${sepayModalData.orderId}`);
                }}
                className="w-full min-h-[44px] py-3 px-6 bg-[#1E1B18] hover:bg-[#332E29] text-white font-semibold text-sm transition-colors flex items-center justify-center gap-2 rounded-full cursor-pointer"
              >
                <Package className="w-4 h-4" />
                <span>Xem chi tiết đơn hàng</span>
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
