import { NextRequest, NextResponse } from 'next/server';
import {
  ACCESS_COOKIE,
  REFRESH_COOKIE,
  isAdminToken,
  isTokenExpired,
} from '@/lib/auth';

export function middleware(request: NextRequest) {
  const { pathname } = request.nextUrl;

  if (
    pathname.startsWith('/_next') ||
    pathname.startsWith('/api') ||
    pathname.startsWith('/tripo-api') ||
    pathname === '/icon.svg' ||
    pathname === '/favicon.ico'
  ) {
    return NextResponse.next();
  }

  const accessToken = request.cookies.get(ACCESS_COOKIE)?.value;
  const refreshToken = request.cookies.get(REFRESH_COOKIE)?.value;

  const hasValidAccess =
    Boolean(accessToken) && !isTokenExpired(accessToken!) && isAdminToken(accessToken!);
  const canRefresh = Boolean(refreshToken);
  const isAuthenticated = hasValidAccess || canRefresh;

  if (pathname === '/login') {
    if (hasValidAccess) {
      return NextResponse.redirect(new URL('/', request.url));
    }
    return NextResponse.next();
  }

  if (!isAuthenticated) {
    const loginUrl = new URL('/login', request.url);
    loginUrl.searchParams.set('callbackUrl', pathname);
    return NextResponse.redirect(loginUrl);
  }

  if (accessToken && !isTokenExpired(accessToken) && !isAdminToken(accessToken)) {
    const loginUrl = new URL('/login', request.url);
    return NextResponse.redirect(loginUrl);
  }

  return NextResponse.next();
}

export const config = {
  matcher: [
    // Skip Next internals, API routes, Tripo proxy and static assets so the
    // login page can load its favicon/icons without an auth redirect.
    '/((?!_next/static|_next/image|api|tripo-api|favicon.ico|icon.svg|favicon.svg|icons.svg|.*\\.(?:svg|png|jpg|jpeg|gif|webp|ico)$).*)',
  ],
};
