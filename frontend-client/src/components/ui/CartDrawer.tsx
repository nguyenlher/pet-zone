'use client';

import React, { useEffect } from 'react';
import { motion, AnimatePresence } from 'framer-motion';
import { X, Plus, Minus, Trash2, ShoppingBag, ArrowRight, Truck } from 'lucide-react';
import { useCart } from '../../context/CartContext';
import { useRouter } from 'next/navigation';

export const CartDrawer: React.FC = () => {
  const router = useRouter();
  const {
    cart,
    isCartOpen,
    setIsCartOpen,
    removeFromCart,
    updateQuantity,
    subtotal,
    totalItems,
  } = useCart();

  useEffect(() => {
    if (!isCartOpen) return;
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setIsCartOpen(false);
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [isCartOpen, setIsCartOpen]);

  const FREE_SHIPPING_THRESHOLD = 500000;
  const progressPercent = Math.min(100, (subtotal / FREE_SHIPPING_THRESHOLD) * 100);
  const remainingForFreeShipping = Math.max(0, FREE_SHIPPING_THRESHOLD - subtotal);

  const formattedSubtotal = new Intl.NumberFormat('vi-VN', {
    style: 'currency',
    currency: 'VND',
  }).format(subtotal);

  const formattedRemaining = new Intl.NumberFormat('vi-VN', {
    style: 'currency',
    currency: 'VND',
  }).format(remainingForFreeShipping);

  const handleCheckout = () => {
    setIsCartOpen(false);
    router.push('/checkout');
  };

  return (
    <AnimatePresence>
      {isCartOpen && (
        <>
          {/* Backdrop */}
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            onClick={() => setIsCartOpen(false)}
            className="fixed inset-0 bg-black/50 backdrop-blur-sm z-50 cursor-pointer"
          />

          {/* Drawer Panel */}
          <motion.div
            initial={{ x: '100%' }}
            animate={{ x: 0 }}
            exit={{ x: '100%' }}
            transition={{ type: 'spring', damping: 30, stiffness: 300 }}
            role="dialog"
            aria-modal="true"
            aria-label="Giỏ hàng"
            className="fixed top-0 right-0 h-full w-full max-w-md bg-[#F8F5F0] shadow-[0_20px_48px_rgba(30,27,24,0.14)] z-50 flex flex-col border-l border-[#1E1B18]/10 rounded-l-3xl overflow-hidden"
          >
            {/* Header */}
            <div className="p-5 border-b border-[#1E1B18]/10 flex items-center justify-between bg-white">
              <div className="flex items-center gap-2.5">
                <ShoppingBag className="w-4 h-4 text-[#C85A32]" />
                <h2 className="font-bold text-[#1E1B18] text-base">Giỏ Hàng</h2>
                <span className="text-xs px-2.5 py-0.5 rounded-full bg-[#EFEAE2] font-semibold text-[#1E1B18]">
                  {totalItems}
                </span>
              </div>
              <button
                onClick={() => setIsCartOpen(false)}
                aria-label="Đóng giỏ hàng"
                className="w-11 h-11 rounded-full border border-[#1E1B18]/10 bg-white hover:bg-[#EFEAE2] flex items-center justify-center transition-colors cursor-pointer"
              >
                <X className="w-4 h-4 text-[#1E1B18]" />
              </button>
            </div>

            {/* Free Shipping Progress Indicator */}
            <div className="px-5 py-3.5 bg-[#EFEAE2]/70 border-b border-[#1E1B18]/10 text-xs">
              <div className="flex items-center gap-2 text-[#5C5650] font-medium mb-2">
                <Truck className="w-3.5 h-3.5 text-[#1E1B18] shrink-0" />
                {remainingForFreeShipping > 0 ? (
                  <span>
                    Mua thêm <strong className="text-[#1E1B18]">{formattedRemaining}</strong> để được miễn phí vận chuyển.
                  </span>
                ) : (
                  <span className="text-[#2F6B4F] font-bold">
                    Đủ điều kiện Miễn phí vận chuyển.
                  </span>
                )}
              </div>
              <div className="w-full h-1.5 bg-white rounded-full overflow-hidden">
                <div
                  className="h-full bg-[#2F6B4F] rounded-full transition-all duration-300"
                  style={{ width: `${progressPercent}%` }}
                />
              </div>
            </div>

            {/* Item List */}
            <div className="flex-1 overflow-y-auto p-5 space-y-3">
              {cart.length === 0 ? (
                <div className="h-full flex flex-col items-center justify-center text-center p-6 space-y-4">
                  <div className="w-14 h-14 rounded-2xl bg-[#EAE2E4]/60 flex items-center justify-center text-[#E58A94]">
                    <ShoppingBag className="w-6 h-6" />
                  </div>
                  <div className="space-y-1">
                    <h3 className="font-bold text-[#1D1F24] text-sm">Giỏ hàng đang trống</h3>
                    <p className="text-xs text-[#6B6E78] max-w-xs">
                      Khám phá bộ sưu tập sản phẩm và thêm vào giỏ nhé.
                    </p>
                  </div>
                  <button
                    onClick={() => setIsCartOpen(false)}
                    className="px-6 py-2.5 bg-[#111834] text-white text-xs font-semibold hover:bg-[#1c264f] transition-colors rounded-full cursor-pointer"
                  >
                    Khám phá sản phẩm
                  </button>
                </div>
              ) : (
                cart.map((item) => (
                  <div
                    key={`${item.product.id}-${item.selectedColor || 'default'}`}
                    className="flex gap-3.5 p-3.5 rounded-2xl bg-white border border-[#111834]/5 shadow-sm"
                  >
                    <img
                      src={item.product.image}
                      alt={item.product.name}
                      className="w-18 h-18 rounded-xl object-cover bg-[#F7F3F4] shrink-0"
                    />
                    <div className="flex-1 flex flex-col justify-between">
                      {/* Title & Price on the Right */}
                      <div className="flex items-start justify-between gap-3">
                        <div className="min-w-0 flex-1">
                          <h4 className="font-bold text-[#1D1F24] text-xs line-clamp-1">
                            {item.product.name}
                          </h4>
                          {item.selectedColor && (
                            <span className="text-[11px] text-[#6B6E78] block mt-0.5">
                              Màu: {item.selectedColor}
                            </span>
                          )}
                        </div>
                        <div className="text-right shrink-0">
                          <span className="text-xs font-bold text-[#111834]">
                            {new Intl.NumberFormat('vi-VN', {
                              style: 'currency',
                              currency: 'VND',
                            }).format(item.product.price * item.quantity)}
                          </span>
                        </div>
                      </div>

                      <div className="flex items-center justify-between pt-2">
                        {/* Quantity Controls */}
                        {Boolean(
                          item.product.isPet ||
                          item.product.categorySlug === 'thu-cung' ||
                          item.product.category?.toLowerCase().includes('thú cưng')
                        ) ? (
                          <div className="flex items-center gap-2">
                            <div className="flex items-center border border-[#111834]/10 rounded-full bg-[#FBF9FA] px-1">
                              <button
                                disabled
                                className="p-1 text-neutral-300 cursor-not-allowed opacity-30"
                                title="Số lượng tối thiểu là 1"
                              >
                                <Minus className="w-3 h-3" />
                              </button>
                              <span className="px-2 text-xs font-bold text-[#111834] font-mono">
                                1
                              </span>
                              <button
                                disabled
                                className="p-1 text-neutral-300 cursor-not-allowed opacity-30"
                                title="Thú cưng chỉ có một cá thể duy nhất"
                              >
                                <Plus className="w-3 h-3" />
                              </button>
                            </div>
                          </div>
                        ) : (
                          <div className="flex items-center border border-[#111834]/10 rounded-full bg-white px-1">
                            <button
                              disabled={item.quantity <= 1}
                              onClick={() => updateQuantity(item.product.id, -1)}
                              className={`p-1 transition-colors ${
                                item.quantity <= 1
                                  ? 'text-neutral-300 cursor-not-allowed opacity-30'
                                  : 'text-[#6B6E78] hover:text-[#111834] cursor-pointer'
                              }`}
                              title={item.quantity <= 1 ? 'Số lượng tối thiểu là 1' : 'Giảm số lượng'}
                            >
                              <Minus className="w-3 h-3" />
                            </button>
                            <span className="px-2 text-xs font-bold text-[#111834] font-mono">
                              {item.quantity}
                            </span>
                            <button
                              onClick={() => updateQuantity(item.product.id, 1)}
                              className="p-1 text-[#6B6E78] hover:text-[#111834] cursor-pointer"
                              title="Tăng số lượng"
                            >
                              <Plus className="w-3 h-3" />
                            </button>
                          </div>
                        )}

                        {/* Remove */}
                        <button
                          onClick={() => removeFromCart(item.product.id)}
                          className="text-neutral-400 hover:text-[#E58A94] transition-colors p-1 cursor-pointer"
                          title="Xoá sản phẩm khỏi giỏ"
                          aria-label="Xoá sản phẩm"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      </div>
                    </div>
                  </div>
                ))
              )}
            </div>

            {/* Footer / Subtotal / Checkout */}
            {cart.length > 0 && (
              <div className="p-5 border-t border-[#111834]/10 bg-white space-y-3">
                <div className="flex items-center justify-between text-xs">
                  <span className="text-[#6B6E78] font-medium">Tạm tính:</span>
                  <span className="font-extrabold text-base text-[#111834]">{formattedSubtotal}</span>
                </div>
                <button
                  onClick={handleCheckout}
                  className="w-full py-3.5 bg-[#111834] hover:bg-[#1c264f] text-white font-semibold text-xs flex items-center justify-center gap-2 transition-colors rounded-full cursor-pointer shadow-md"
                >
                  <span>Tiến Hành Đặt Hàng</span>
                  <ArrowRight className="w-3.5 h-3.5" />
                </button>
              </div>
            )}
          </motion.div>
        </>
      )}
    </AnimatePresence>
  );
};
