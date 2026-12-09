import { NextRequest, NextResponse } from 'next/server';
import {
  API_GATEWAY_URL,
  ACCESS_COOKIE,
  REFRESH_COOKIE,
  isAdminToken,
  isTokenExpired,
  getUserInfoFromToken,
} from '@/lib/auth';

export async function GET(request: NextRequest) {
  let accessToken = request.cookies.get(ACCESS_COOKIE)?.value;
  const refreshToken = request.cookies.get(REFRESH_COOKIE)?.value;
  let refreshedAccessToken: string | null = null;

  if ((!accessToken || isTokenExpired(accessToken)) && refreshToken) {
    try {
      const url = new URL(`${API_GATEWAY_URL}/api/auth/refresh`);
      url.searchParams.set('refreshToken', refreshToken);
      const refreshRes = await fetch(url.toString(), { method: 'POST' });
      if (refreshRes.ok) {
        const data = await refreshRes.json();
        if (data?.access_token && isAdminToken(data.access_token)) {
          accessToken = data.access_token;
          refreshedAccessToken = data.access_token;
        }
      }
    } catch {
      accessToken = undefined;
    }
  }

  if (!accessToken || isTokenExpired(accessToken) || !isAdminToken(accessToken)) {
    return NextResponse.json({ authenticated: false, user: null }, { status: 401 });
  }

  const user = getUserInfoFromToken(accessToken);
  const response = NextResponse.json({ authenticated: true, user });

  if (refreshedAccessToken) {
    response.cookies.set(ACCESS_COOKIE, refreshedAccessToken, {
      httpOnly: true,
      sameSite: 'lax',
      secure: process.env.NODE_ENV === 'production',
      path: '/',
      maxAge: 60 * 60,
    });
  }

  return response;
}
