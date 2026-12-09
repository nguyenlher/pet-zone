import { NextRequest, NextResponse } from 'next/server';
import {
  API_GATEWAY_URL,
  ACCESS_COOKIE,
  REFRESH_COOKIE,
  isAdminToken,
  isTokenExpired,
} from '@/lib/auth';

async function handleProxy(
  request: NextRequest,
  context: { params: Promise<{ path: string[] }> }
) {
  const { path } = await context.params;
  let accessToken = request.cookies.get(ACCESS_COOKIE)?.value;
  const refreshToken = request.cookies.get(REFRESH_COOKIE)?.value;
  let newAccessToken: string | null = null;

  if ((!accessToken || isTokenExpired(accessToken)) && refreshToken) {
    try {
      const refreshUrl = new URL(`${API_GATEWAY_URL}/api/auth/refresh`);
      refreshUrl.searchParams.set('refreshToken', refreshToken);
      const refreshRes = await fetch(refreshUrl.toString(), { method: 'POST' });
      if (refreshRes.ok) {
        const data = await refreshRes.json();
        if (data?.access_token && isAdminToken(data.access_token)) {
          accessToken = data.access_token;
          newAccessToken = data.access_token;
        }
      }
    } catch {
      accessToken = undefined;
    }
  }

  const targetUrl = new URL(`${API_GATEWAY_URL}/${path.join('/')}`);
  request.nextUrl.searchParams.forEach((value, key) => {
    targetUrl.searchParams.append(key, value);
  });

  const headers = new Headers();
  const contentType = request.headers.get('content-type');
  if (contentType) {
    headers.set('content-type', contentType);
  }
  if (accessToken && !isTokenExpired(accessToken)) {
    headers.set('authorization', `Bearer ${accessToken}`);
  }

  const hasBody = !['GET', 'HEAD'].includes(request.method.toUpperCase());
  const body = hasBody ? await request.arrayBuffer() : undefined;

  try {
    const upstream = await fetch(targetUrl.toString(), {
      method: request.method,
      headers,
      body,
    });

    const responseHeaders = new Headers();
    const upstreamContentType = upstream.headers.get('content-type');
    if (upstreamContentType) {
      responseHeaders.set('content-type', upstreamContentType);
    }

    const resBody = await upstream.arrayBuffer();
    const response = new NextResponse(resBody, {
      status: upstream.status,
      headers: responseHeaders,
    });

    if (newAccessToken) {
      response.cookies.set(ACCESS_COOKIE, newAccessToken, {
        httpOnly: true,
        sameSite: 'lax',
        secure: process.env.NODE_ENV === 'production',
        path: '/',
        maxAge: 60 * 60,
      });
    }

    return response;
  } catch (error) {
    console.error('[admin/proxy] Upstream error:', error);
    return NextResponse.json(
      { message: 'Không thể kết nối tới API Gateway.' },
      { status: 502 }
    );
  }
}

export {
  handleProxy as GET,
  handleProxy as POST,
  handleProxy as PUT,
  handleProxy as PATCH,
  handleProxy as DELETE,
};
