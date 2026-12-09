'use client';

import React, { useState, useEffect, useMemo } from 'react';
import dynamic from 'next/dynamic';
import { motion, AnimatePresence } from 'framer-motion';
import { X, Star, Plus, Minus, Check, Box, Image as ImageIcon, ShieldCheck } from 'lucide-react';
import { useCart } from '../../context/CartContext';
import { PET_3D_MODELS } from '@/constants/pet3dModels';
import { isPetItem, type StoreItem } from '@/types';

// Dynamic import with ssr: false for mobile & bundle optimization
const QuickView3DViewer = dynamic(
  () => import('../3d/QuickView3DViewer'),
  {
    ssr: false,
    loading: () => (
      <div className="w-full h-full min-h-[300px] sm:min-h-[360px] flex flex-col items-center justify-center bg-[#EFEAE2] text-[#5C5650] text-xs p-6 text-center rounded-2xl">
        <div className="w-6 h-6 border-2 border-[#C85A32] border-t-transparent rounded-full animate-spin mb-3" />
        <span className="font-semibold text-[#1E1B18]">Đang nạp mô hình 3D...</span>
        <span className="text-xs text-[#5C5650] mt-1">Tối ưu hóa đồ họa WebGL</span>
      </div>
    ),
  }
);

export const QuickViewModal: React.FC = () => {
  const { quickViewProduct } = useCart();

  return (
    <AnimatePresence>
      {quickViewProduct && (
        <QuickViewModalContent key={quickViewProduct.id} product={quickViewProduct} />
      )}
    </AnimatePresence>
  );
};

interface QuickViewModalContentProps {
  product: StoreItem;
}

const QuickViewModalContent: React.FC<QuickViewModalContentProps> = ({ product }) => {
  const { setQuickViewProduct, addToCart, cart, setIsCartOpen } = useCart();
  const quickViewProduct = product;
  const [selectedColor, setSelectedColor] = useState<string | undefined>(product.colors?.[0]?.name);
  const [quantity, setQuantity] = useState(1);
  const [activeImageIndex, setActiveImageIndex] = useState(0);
  const [isAdded, setIsAdded] = useState(false);
  const [viewMode, setViewMode] = useState<'image' | '3d'>('image');
  const [isHoveredOnImage, setIsHoveredOnImage] = useState(false);

  // Check if current product is a pet (unique living individual)
  const isPet = quickViewProduct ? isPetItem(quickViewProduct) : false;

  const isItemInCart = quickViewProduct
    ? cart.some((item) => item.product.id === quickViewProduct.id)
    : false;

  // Resolve displayName formatted as Type + Breed for pets (e.g. Chó Poodle, Mèo Bengal)
  const displayName = useMemo(() => {
    if (!quickViewProduct) return '';
    if (!isPetItem(quickViewProduct)) return quickViewProduct.name;

    let breed = quickViewProduct.breedName;
    if (!breed) {
      const match = quickViewProduct.name.match(/^.+?\s*\((.+?)\)$/);
      breed = match ? match[1].trim() : quickViewProduct.name;
    }

    const type =
      quickViewProduct.petTypeName ||
      (breed.toLowerCase().includes('mèo') || quickViewProduct.description?.toLowerCase().includes('mèo')
        ? 'Mèo'
        : 'Chó');

    if (!breed.toLowerCase().startsWith('chó') && !breed.toLowerCase().startsWith('mèo')) {
      return `${type} ${breed}`;
    }
    return breed;
  }, [quickViewProduct]);

  // Resolve matching 3D model for pet
  const resolvedModelUrl = useMemo(() => {
    if (!quickViewProduct) return undefined;
    if (quickViewProduct.modelUrl) return quickViewProduct.modelUrl;

    const searchStr = `${quickViewProduct.name} ${(quickViewProduct.tags || []).join(' ')} ${
      quickViewProduct.specs?.['Giống'] || ''
    }`.toLowerCase();

    const matched = PET_3D_MODELS.find(
      (m) =>
        searchStr.includes(m.breed.toLowerCase()) ||
        searchStr.includes(m.name.toLowerCase()) ||
        searchStr.includes(m.id.toLowerCase()) ||
        m.breed.toLowerCase().includes(searchStr)
    );

    if (matched) return matched.modelUrl;

    if (isPet) {
      const isCat = searchStr.includes('mèo') || searchStr.includes('cat');
      return isCat ? PET_3D_MODELS[12].modelUrl : PET_3D_MODELS[0].modelUrl;
    }

    return undefined;
  }, [quickViewProduct, isPet]);

  const images = useMemo(() => {
    if (!quickViewProduct) return [];
    return [quickViewProduct.image, quickViewProduct.hoverImage].filter(
      (img, idx, arr) => Boolean(img) && arr.indexOf(img) === idx
    );
  }, [quickViewProduct]);

  const currentColor = selectedColor || quickViewProduct?.colors?.[0]?.name;
  const selectedColorObj = quickViewProduct?.colors?.find((c) => c.name === currentColor);
  const currentColorHex = selectedColorObj?.hex || '#171717';

  // Close modal with Escape key
  useEffect(() => {
    if (!quickViewProduct) return;
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setQuickViewProduct(null);
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [quickViewProduct, setQuickViewProduct]);

  const handleAdd = () => {
    if (!quickViewProduct) return;
    if (isPet && isItemInCart) {
      setQuickViewProduct(null);
      setIsCartOpen(true);
      return;
    }
    addToCart(quickViewProduct, isPet ? 1 : quantity, currentColor);
    setIsAdded(true);
    setTimeout(() => {
      setIsAdded(false);
      setQuickViewProduct(null);
    }, 1000);
  };

  const formattedPrice = quickViewProduct
    ? new Intl.NumberFormat('vi-VN', {
        style: 'currency',
        currency: 'VND',
      }).format(quickViewProduct.price)
    : '';

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 sm:p-6 overflow-y-auto">
          {/* Backdrop */}
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            onClick={() => setQuickViewProduct(null)}
            className="fixed inset-0 bg-black/60 backdrop-blur-sm cursor-pointer"
          />

        {/* Modal Window */}
        <motion.div
          initial={{ scale: 0.98, opacity: 0, y: 10 }}
          animate={{ scale: 1, opacity: 1, y: 0 }}
          exit={{ scale: 0.98, opacity: 0, y: 10 }}
          transition={{ duration: 0.18, ease: 'easeOut' }}
          role="dialog"
          aria-modal="true"
          aria-label={displayName || 'Chi tiết sản phẩm'}
          className="relative w-full max-w-3xl bg-white rounded-3xl shadow-[0_20px_48px_rgba(30,27,24,0.14)] overflow-hidden z-10 border border-[#1E1B18]/10"
        >
          {/* Close button */}
          <button
            type="button"
            onClick={() => setQuickViewProduct(null)}
            className="absolute top-4 right-4 z-30 w-11 h-11 rounded-full bg-white border border-[#1E1B18]/10 hover:bg-[#EFEAE2] flex items-center justify-center transition-colors cursor-pointer shadow-sm"
            title="Đóng cửa sổ"
            aria-label="Đóng cửa sổ"
          >
            <X className="w-4 h-4 text-[#1E1B18]" />
          </button>

          <div className="grid grid-cols-1 md:grid-cols-2">
            {/* Left Media Viewport */}
            <div className="p-6 bg-[#F8F5F0] flex flex-col justify-between border-b md:border-b-0 md:border-r border-[#1E1B18]/10">
              {/* Media Switcher Tab: Shows 2 tabs for pets, single tab for other products */}
              <div className="flex rounded-full p-1 bg-[#EFEAE2] mb-4">
                <button
                  type="button"
                  onClick={() => setViewMode('image')}
                  className={`flex-1 min-h-[40px] py-2 text-xs font-semibold rounded-full transition-colors flex items-center justify-center gap-1.5 cursor-pointer ${
                    viewMode === 'image'
                      ? 'bg-[#1E1B18] text-white shadow-sm'
                      : 'bg-transparent text-[#5C5650] hover:text-[#1E1B18]'
                  }`}
                >
                  <ImageIcon className="w-3.5 h-3.5" />
                  <span>Hình ảnh ({images.length})</span>
                </button>
                {isPet && (
                  <button
                    type="button"
                    onClick={() => setViewMode('3d')}
                    className={`flex-1 min-h-[40px] py-2 text-xs font-semibold rounded-full transition-colors flex items-center justify-center gap-1.5 cursor-pointer ${
                      viewMode === '3d'
                        ? 'bg-[#C85A32] text-white shadow-sm'
                        : 'bg-transparent text-[#5C5650] hover:text-[#1E1B18]'
                    }`}
                  >
                    <Box className="w-3.5 h-3.5" />
                    <span>Mô hình 3D</span>
                  </button>
                )}
              </div>

              {/* Viewport Content */}
              {!isPet || viewMode === 'image' ? (
                <div
                  onMouseEnter={() => setIsHoveredOnImage(true)}
                  onMouseLeave={() => setIsHoveredOnImage(false)}
                  className="flex flex-col justify-between flex-1"
                >
                  <div>
                    <div className="relative aspect-square rounded-2xl overflow-hidden bg-white border border-[#111834]/5 shadow-sm">
                      <img
                        src={images[activeImageIndex]}
                        alt={displayName || quickViewProduct.name}
                        className="w-full h-full object-cover transition-opacity duration-300"
                      />
                      {images.length > 1 && (
                        <div className="absolute bottom-3 right-3 px-2.5 py-0.5 rounded-full bg-[#111834]/75 text-white text-[11px] font-mono">
                          {activeImageIndex + 1} / {images.length}
                        </div>
                      )}
                    </div>

                    {/* Image Navigation Dots */}
                    <div className="flex items-center justify-center gap-1.5 mt-2.5">
                      {(images.length > 0 ? images : [quickViewProduct.image]).map((_, dotIdx) => (
                        <button
                          key={dotIdx}
                          type="button"
                          onClick={() => setActiveImageIndex(dotIdx)}
                          className="p-1 cursor-pointer transition-all"
                          title={`Chuyển đến ảnh ${dotIdx + 1}`}
                        >
                          <span
                            className={`block rounded-full transition-all ${
                              activeImageIndex === dotIdx
                                ? 'w-2 h-2 bg-[#E58A94] scale-110'
                                : 'w-1.5 h-1.5 bg-[#111834]/20 hover:bg-[#111834]/40'
                            }`}
                          />
                        </button>
                      ))}
                    </div>
                  </div>

                  {/* Image Thumbnails */}
                  <div className="flex items-center gap-2.5 mt-4">
                    {images.map((img, i) => {
                      const isSelected = activeImageIndex === i;
                      return (
                        <button
                          key={i}
                          type="button"
                          onClick={() => {
                            setViewMode('image');
                            setActiveImageIndex(i);
                          }}
                          className={`relative w-14 h-14 p-0.5 rounded-xl transition-all cursor-pointer overflow-hidden ${
                            isSelected
                              ? 'border-2 border-[#E58A94] bg-white shadow-sm'
                              : 'border border-[#111834]/10 bg-white/70 hover:border-[#111834]/30'
                          }`}
                          title={`Ảnh ${i + 1}`}
                        >
                          <div className="w-full h-full overflow-hidden relative rounded-lg">
                            <img
                              src={img}
                              alt="thumb"
                              className={`w-full h-full object-cover transition-opacity duration-200 ${
                                isSelected ? 'opacity-100' : 'opacity-45'
                              }`}
                            />
                          </div>
                        </button>
                      );
                    })}
                  </div>
                </div>
              ) : (
                <div className="flex flex-col justify-between flex-1">
                  <div className="relative aspect-square rounded-2xl overflow-hidden bg-white border border-[#111834]/5 shadow-sm">
                    <QuickView3DViewer
                      modelUrl={resolvedModelUrl}
                      isPet={isPet}
                      productName={displayName || quickViewProduct.name}
                      productColor={currentColorHex}
                    />
                  </div>

                  {/* 3D Gesture info */}
                  <div className="mt-4 text-xs">
                    <div className="p-3 rounded-xl border border-[#111834]/10 bg-white flex items-center justify-between">
                      <span className="text-[11px] text-[#6B6E78] font-medium">
                        Thao tác
                      </span>
                      <span className="text-[#111834] font-semibold text-xs">
                        Xoay 360° & Thu phóng
                      </span>
                    </div>
                  </div>
                </div>
              )}
            </div>

            {/* Right Product Details */}
            <div className="p-6 sm:p-8 flex flex-col justify-between space-y-5">
              <div>
                <span className="inline-block text-xs font-semibold text-[#C85A32]">
                  {quickViewProduct.category}
                </span>

                <h2 className="text-2xl font-bold text-[#1E1B18] tracking-tight mt-1">
                  {displayName}
                </h2>

                <div className="flex items-center gap-2 mt-2">
                  <div className="flex items-center text-[#1E1B18] font-semibold text-xs">
                    <Star className="w-3.5 h-3.5 fill-[#E59E2A] text-[#E59E2A] mr-1" />
                    {quickViewProduct.rating}
                  </div>
                  <span className="text-xs text-[#5C5650]">
                    ({quickViewProduct.reviewsCount} đánh giá)
                  </span>
                </div>

                <div className="text-2xl font-extrabold text-[#1E1B18] tracking-tight mt-3">
                  {formattedPrice}
                </div>

                {isPet && (
                  <div className="mt-3 p-3 rounded-xl bg-[#2F6B4F]/10 border border-[#2F6B4F]/20 flex items-center gap-2 text-xs font-medium text-[#2F6B4F]">
                    <ShieldCheck className="w-4 h-4 shrink-0" />
                    <span>Có sổ tiêm phòng đầy đủ &amp; bảo hành sức khỏe 7 ngày.</span>
                  </div>
                )}

                <p className="text-[#5C5650] text-sm mt-3 leading-relaxed">
                  {quickViewProduct.description}
                </p>

                {/* Colors */}
                {quickViewProduct.colors && (
                  <div className="mt-4">
                    <span className="text-xs font-semibold text-[#1D1F24] block mb-2">
                      Phiên bản màu:
                    </span>
                    <div className="flex flex-wrap items-center gap-2">
                      {quickViewProduct.colors.map((c) => (
                        <button
                          key={c.name}
                          type="button"
                          onClick={() => setSelectedColor(c.name)}
                          className={`px-3.5 py-1.5 rounded-full text-xs font-medium border flex items-center gap-2 cursor-pointer transition-colors ${
                            currentColor === c.name
                              ? 'border-[#111834] bg-[#111834] text-white'
                              : 'border-[#111834]/15 bg-white text-[#5B5E66] hover:border-[#111834]/40'
                          }`}
                        >
                          <span
                            className="w-2.5 h-2.5 rounded-full border border-black/15"
                            style={{ backgroundColor: c.hex }}
                          />
                          {c.name}
                        </button>
                      ))}
                    </div>
                  </div>
                )}

                {/* Specs */}
                {quickViewProduct.specs && (
                  <div className="mt-4 pt-4 border-t border-[#111834]/5 grid grid-cols-2 gap-2 text-xs">
                    {Object.entries(quickViewProduct.specs).map(([k, v]) => (
                      <div key={k} className="p-2.5 bg-[#FBF9FA] border border-[#111834]/5 rounded-xl">
                        <span className="text-[#6B6E78] block text-[10px] font-medium">
                          {k}
                        </span>
                        <span className="text-[#1D1F24] font-semibold">{v}</span>
                      </div>
                    ))}
                  </div>
                )}
              </div>

              {/* Action Buttons */}
              <div className="pt-4 border-t border-[#111834]/5 flex flex-col sm:flex-row items-stretch sm:items-center gap-3">
                {/* Qty */}
                <div className="flex flex-col gap-1">
                  <div
                    className={`flex items-center border rounded-full px-2 py-1.5 self-start ${
                      isPet
                        ? 'border-[#111834]/10 bg-[#FBF9FA] opacity-80 cursor-not-allowed'
                        : 'border-[#111834]/15 bg-white'
                    }`}
                  >
                    <button
                      type="button"
                      disabled={isPet || quantity <= 1}
                      onClick={() => !isPet && setQuantity((q) => Math.max(1, q - 1))}
                      className="p-1 text-[#6B6E78] hover:text-[#111834] disabled:opacity-30 disabled:cursor-not-allowed cursor-pointer"
                      title={
                        isPet
                          ? 'Mỗi thú cưng là một cá thể độc lập duy nhất (Số lượng: 1)'
                          : 'Giảm số lượng'
                      }
                    >
                      <Minus className="w-3.5 h-3.5" />
                    </button>
                    <span className="px-3 text-xs font-bold font-mono text-[#111834]">{quantity}</span>
                    <button
                      type="button"
                      disabled={isPet}
                      onClick={() => !isPet && setQuantity((q) => q + 1)}
                      className="p-1 text-[#6B6E78] hover:text-[#111834] disabled:opacity-30 disabled:cursor-not-allowed cursor-pointer"
                      title={
                        isPet
                          ? 'Mỗi thú cưng là một cá thể độc lập duy nhất (Số lượng: 1)'
                          : 'Tăng số lượng'
                      }
                    >
                      <Plus className="w-3.5 h-3.5" />
                    </button>
                  </div>
                </div>

                {/* Add CTA */}
                <button
                  type="button"
                  onClick={handleAdd}
                  className={`flex-1 min-h-[48px] py-3.5 px-6 rounded-full font-semibold text-sm flex items-center justify-center gap-2 transition-colors cursor-pointer shadow-sm ${
                    (isPet && isItemInCart) || isAdded
                      ? 'bg-[#2F6B4F] text-white'
                      : 'bg-[#C85A32] text-white hover:bg-[#A94724]'
                  }`}
                >
                  {(isPet && isItemInCart) || isAdded ? (
                    <>
                      <Check className="w-4 h-4" />
                      <span>Đã có trong giỏ</span>
                    </>
                  ) : (
                    <>
                      <Plus className="w-4 h-4" />
                      <span>{isPet ? 'Đón bé về nhà' : 'Thêm vào giỏ hàng'}</span>
                    </>
                  )}
                </button>
              </div>
            </div>
          </div>
        </motion.div>
    </div>
  );
};
