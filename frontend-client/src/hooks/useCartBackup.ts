'use client';

import { useCallback, useSyncExternalStore } from 'react';

const BACKUP_KEY = 'petzone_cart_backup';
const BACKUP_EVENT = 'petzone:cart-backup';

function readBackup(): boolean {
  try {
    const raw = window.localStorage.getItem(BACKUP_KEY);
    if (!raw) return false;
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) && parsed.length > 0;
  } catch {
    return false;
  }
}

function subscribe(callback: () => void) {
  window.addEventListener('storage', callback);
  window.addEventListener(BACKUP_EVENT, callback);
  return () => {
    window.removeEventListener('storage', callback);
    window.removeEventListener(BACKUP_EVENT, callback);
  };
}

/**
 * Tracks whether a backup cart exists in localStorage without setState-in-effect.
 * Call notifyBackupChange() after writing/removing the backup key in the same tab.
 */
export function useCartBackup() {
  const hasBackup = useSyncExternalStore(subscribe, readBackup, () => false);

  const notifyBackupChange = useCallback(() => {
    window.dispatchEvent(new Event(BACKUP_EVENT));
  }, []);

  return { hasBackup, notifyBackupChange };
}
