'use client';

import React from 'react';
import { useCart } from '../../context/CartContext';
import { motion, AnimatePresence } from 'framer-motion';
import { ShoppingBag, X } from 'lucide-react';

export const ToastNotification: React.FC = () => {
  const { toastMessage, setToastMessage, setIsCartOpen } = useCart();

  return (
    <div className="fixed bottom-6 left-6 z-50 pointer-events-none">
      <AnimatePresence>
        {toastMessage && (
          <motion.div
            initial={{ opacity: 0, y: 20, scale: 0.95 }}
            animate={{ opacity: 1, y: 0, scale: 1 }}
            exit={{ opacity: 0, y: 20, scale: 0.95 }}
            className="pointer-events-auto bg-[#111834] text-white px-5 py-3.5 rounded-2xl shadow-[0_14px_34px_rgba(17,24,52,0.22)] border border-white/10 flex items-center gap-3.5 max-w-sm"
          >
            <div className="w-9 h-9 rounded-full bg-[#E58A94] text-white flex items-center justify-center shrink-0">
              <ShoppingBag className="w-4 h-4" />
            </div>

            <div className="flex-1 text-xs">
              <p className="font-medium text-white">{toastMessage}</p>
            </div>

            <button
              onClick={() => setIsCartOpen(true)}
              className="px-3.5 py-1.5 rounded-full bg-white/15 hover:bg-white/25 text-xs font-semibold text-white transition-colors cursor-pointer shrink-0"
            >
              Mở giỏ
            </button>

            <button
              onClick={() => setToastMessage(null)}
              className="text-white/60 hover:text-white p-1 cursor-pointer"
            >
              <X className="w-3.5 h-3.5" />
            </button>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
};
