import { NextRequest, NextResponse } from 'next/server';
import { API_GATEWAY_URL, ACCESS_COOKIE, REFRESH_COOKIE } from '@/lib/auth';

export async function POST(request: NextRequest) {
  const refreshToken = request.cookies.get(REFRESH_COOKIE)?.value;

  if (refreshToken) {
    try {
      const url = new URL(`${API_GATEWAY_URL}/api/auth/logout`);
      url.searchParams.set('refreshToken', refreshToken);
      await fetch(url.toString(), { method: 'POST' });
    } catch {
      // Ignore upstream logout errors and clear local session cookies
    }
  }

  const response = NextResponse.json({ ok: true });
  response.cookies.delete(ACCESS_COOKIE);
  response.cookies.delete(REFRESH_COOKIE);
  return response;
}
