'use client';

import React, { useSyncExternalStore } from 'react';
import { useCartStore } from '@/store/useCartStore';
import { StoreItem, CartItem } from '@/types';

export interface CartContextType {
  cart: CartItem[];
  addToCart: (product: StoreItem, quantity?: number, selectedColor?: string) => void;
  removeFromCart: (productId: string) => void;
  updateQuantity: (productId: string, delta: number) => void;
  clearCart: () => void;
  restoreCart: (items: CartItem[]) => void;
  totalItems: number;
  subtotal: number;
  isCartOpen: boolean;
  setIsCartOpen: (open: boolean) => void;
  quickViewProduct: StoreItem | null;
  setQuickViewProduct: (product: StoreItem | null) => void;
  toastMessage: string | null;
  setToastMessage: (msg: string | null) => void;
  isHydrated?: boolean;
}

const emptySubscribe = () => () => {};

export const useCart = (): CartContextType => {
  const store = useCartStore();
  // false during SSR/first hydration, true on the client afterwards.
  const isHydrated = useSyncExternalStore(emptySubscribe, () => true, () => false);

  // During SSR or before client hydration finishes, provide safe defaults to avoid mismatch, then switch to hydrated cart
  const cart = isHydrated ? store.cart : [];
  const totalItems = cart.reduce((sum, item) => sum + item.quantity, 0);
  const subtotal = cart.reduce((sum, item) => sum + item.product.price * item.quantity, 0);

  return {
    cart,
    addToCart: store.addToCart,
    removeFromCart: store.removeFromCart,
    updateQuantity: store.updateQuantity,
    clearCart: store.clearCart,
    restoreCart: store.restoreCart,
    totalItems,
    subtotal,
    isCartOpen: store.isCartOpen,
    setIsCartOpen: store.setIsCartOpen,
    quickViewProduct: store.quickViewProduct,
    setQuickViewProduct: store.setQuickViewProduct,
    toastMessage: store.toastMessage,
    setToastMessage: store.setToastMessage,
    isHydrated,
  };
};

/**
 * Pass-through CartProvider to ensure layout compatibility without breaking any wrappers
 */
export const CartProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  return <>{children}</>;
};
