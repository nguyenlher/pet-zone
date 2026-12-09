'use client';

import React, { useState } from 'react';
import { StoreItem, isPetItem } from '../../types';
import { Star, Plus, Eye, Check, ShieldCheck } from 'lucide-react';
import { useCart } from '../../context/CartContext';

interface ProductCardProps {
  product: StoreItem;
}

export const ProductCard: React.FC<ProductCardProps> = ({ product }) => {
  const [isHovered, setIsHovered] = useState(false);
  const [isAdded, setIsAdded] = useState(false);
  const { addToCart, setQuickViewProduct, cart, setIsCartOpen } = useCart();

  const isInCart = cart.some((item) => item.product.id === product.id);

  const handleQuickAdd = (e: React.MouseEvent) => {
    e.stopPropagation();
    if (isInCart) {
      setIsCartOpen(true);
      return;
    }
    addToCart(product, 1);
    setIsAdded(true);
    setTimeout(() => setIsAdded(false), 1800);
  };

  const formattedPrice = new Intl.NumberFormat('vi-VN', {
    style: 'currency',
    currency: 'VND',
  }).format(product.price);

  const formattedOriginalPrice = product.originalPrice
    ? new Intl.NumberFormat('vi-VN', {
        style: 'currency',
        currency: 'VND',
      }).format(product.originalPrice)
    : null;

  const isPetProduct = isPetItem(product);

  let displayBadge = product.badge;
  let displayName = product.name;

  if (isPetProduct) {
    if (product.petName) {
      displayBadge = product.petName;
    } else {
      const match = product.name.match(/^(.+?)\s*\((.+?)\)$/);
      if (match) {
        displayBadge = match[1].trim();
      } else if (displayBadge?.toLowerCase() === 'xem 3d' || !displayBadge) {
        displayBadge = product.name;
      }
    }

    if (displayBadge?.toUpperCase() === 'XEM 3D') {
      displayBadge = product.petName || displayName;
    }

    let breed = product.breedName;
    if (!breed) {
      const match = product.name.match(/^.+?\s*\((.+?)\)$/);
      breed = match ? match[1].trim() : product.name;
    }

    const type =
      product.petTypeName ||
      (breed.toLowerCase().includes('mèo') || product.description?.toLowerCase().includes('mèo')
        ? 'Mèo'
        : 'Chó');

    if (!breed.toLowerCase().startsWith('chó') && !breed.toLowerCase().startsWith('mèo')) {
      displayName = `${type} ${breed}`;
    } else {
      displayName = breed;
    }
  } else if (product.soldCount !== undefined) {
    displayBadge = `Đã bán ${product.soldCount}`;
  }

  const petHealthSummary = isPetProduct
    ? product.specs?.['Tiêm phòng'] ||
      product.specs?.['Độ tuổi'] ||
      product.specs?.['Giới tính'] ||
      'Đã kiểm định sức khỏe'
    : null;

  return (
    <article
      onMouseEnter={() => setIsHovered(true)}
      onMouseLeave={() => setIsHovered(false)}
      onClick={() => setQuickViewProduct(product)}
      onKeyDown={(e) => {
        if (e.key === 'Enter' || e.key === ' ') {
          e.preventDefault();
          setQuickViewProduct(product);
        }
      }}
      tabIndex={0}
      role="button"
      aria-label={`Xem chi tiết ${displayName}`}
      className="group relative flex flex-col h-full bg-white border border-[#1E1B18]/10 p-3.5 sm:p-4 transition-all duration-200 hover:-translate-y-0.5 hover:border-[#1E1B18]/25 shadow-[0_2px_10px_rgba(30,27,24,0.05)] select-none cursor-pointer rounded-2xl"
    >
      {/* Image Viewport */}
      <div className="relative w-full aspect-square rounded-xl overflow-hidden bg-[#EFEAE2] flex items-center justify-center">
        <img
          src={product.image}
          alt={displayName}
          className={`absolute inset-0 w-full h-full object-cover transition-opacity duration-300 ${
            isHovered && product.hoverImage ? 'opacity-0' : 'opacity-100'
          }`}
          loading="lazy"
        />
        {product.hoverImage && (
          <img
            src={product.hoverImage}
            alt={`${displayName} góc khác`}
            className={`absolute inset-0 w-full h-full object-cover transition-opacity duration-300 ${
              isHovered ? 'opacity-100' : 'opacity-0'
            }`}
            loading="lazy"
          />
        )}

        {/* Top-left Context Badge */}
        {displayBadge && (
          <span className="absolute top-2.5 left-2.5 z-10 px-2.5 py-1 text-xs font-semibold bg-[#1E1B18]/85 text-white rounded-full backdrop-blur-sm pointer-events-none">
            {displayBadge}
          </span>
        )}

        {/* Top-right Quick View Icon */}
        <button
          type="button"
          onClick={(e) => {
            e.stopPropagation();
            setQuickViewProduct(product);
          }}
          className="absolute top-2.5 right-2.5 z-10 w-9 h-9 rounded-full bg-white/95 border border-[#1E1B18]/10 flex items-center justify-center text-[#1E1B18] hover:bg-[#1E1B18] hover:text-white transition-colors shadow-sm cursor-pointer"
          title="Xem chi tiết"
          aria-label={`Xem chi tiết ${displayName}`}
        >
          <Eye className="w-4 h-4" />
        </button>
      </div>

      {/* Product / Pet Info */}
      <div className="pt-3.5 flex flex-col flex-1 justify-between gap-3">
        <div>
          <div className="flex items-center justify-between text-xs mb-1">
            <span className="font-semibold text-[#C85A32]">
              {isPetProduct ? 'Thú cưng' : product.category}
            </span>
            <div className="flex items-center gap-1 font-semibold text-[#1E1B18]">
              <Star className="w-3.5 h-3.5 fill-[#E59E2A] text-[#E59E2A]" />
              <span>{product.rating}</span>
            </div>
          </div>

          <h3 className="font-bold text-[#1E1B18] text-sm sm:text-base line-clamp-1">
            {displayName}
          </h3>

          {isPetProduct ? (
            <p className="text-xs text-[#2F6B4F] font-medium flex items-center gap-1 mt-1 line-clamp-1">
              <ShieldCheck className="w-3.5 h-3.5 shrink-0" />
              <span>{petHealthSummary}</span>
            </p>
          ) : (
            <p className="text-xs text-[#5C5650] line-clamp-1 mt-1">
              {product.description}
            </p>
          )}
        </div>

        {/* Price + Always-visible Touch CTA (Mobile-first) */}
        <div className="pt-2.5 border-t border-[#1E1B18]/10 flex items-center justify-between gap-2">
          <div className="min-w-0">
            {formattedOriginalPrice && (
              <span className="text-xs text-[#5C5650]/70 line-through block leading-none mb-0.5">
                {formattedOriginalPrice}
              </span>
            )}
            <span className="text-sm sm:text-base font-extrabold text-[#1E1B18] tracking-tight block truncate">
              {formattedPrice}
            </span>
          </div>

          <button
            type="button"
            onClick={handleQuickAdd}
            disabled={!product.inStock}
            className={`min-h-[44px] px-3.5 py-2 rounded-full font-semibold text-xs flex items-center justify-center gap-1.5 transition-colors cursor-pointer shrink-0 disabled:opacity-45 disabled:cursor-not-allowed ${
              isInCart || isAdded
                ? 'bg-[#2F6B4F] text-white'
                : 'bg-[#1E1B18] hover:bg-[#C85A32] text-white'
            }`}
            aria-label={isInCart ? 'Xem trong giỏ hàng' : `Thêm ${displayName} vào giỏ`}
          >
            {isInCart || isAdded ? (
              <>
                <Check className="w-3.5 h-3.5" />
                <span>Trong giỏ</span>
              </>
            ) : (
              <>
                <Plus className="w-3.5 h-3.5" />
                <span>{isPetProduct ? 'Đón bé' : 'Thêm'}</span>
              </>
            )}
          </button>
        </div>
      </div>
    </article>
  );
};
