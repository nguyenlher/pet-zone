import { NextRequest, NextResponse } from 'next/server';
import {
  API_GATEWAY_URL,
  ACCESS_COOKIE,
  REFRESH_COOKIE,
  isAdminToken,
  isTokenExpired,
} from '@/lib/auth';

const TRIPO_BASE_URL = 'https://api.tripo3d.ai/v2/openapi';

/**
 * Resolve a valid admin access token, refreshing it when possible.
 * Tripo is a paid upstream, so this proxy must only be reachable by admins.
 */
async function resolveAdminToken(request: NextRequest) {
  let accessToken = request.cookies.get(ACCESS_COOKIE)?.value;
  const refreshToken = request.cookies.get(REFRESH_COOKIE)?.value;
  let refreshedToken: string | null = null;

  if ((!accessToken || isTokenExpired(accessToken)) && refreshToken) {
    try {
      const refreshUrl = new URL(`${API_GATEWAY_URL}/api/auth/refresh`);
      refreshUrl.searchParams.set('refreshToken', refreshToken);
      const refreshRes = await fetch(refreshUrl.toString(), { method: 'POST' });

      if (refreshRes.ok) {
        const data = await refreshRes.json();
        if (data?.access_token && isAdminToken(data.access_token)) {
          accessToken = data.access_token;
          refreshedToken = data.access_token;
        }
      }
    } catch {
      accessToken = undefined;
    }
  }

  if (!accessToken || isTokenExpired(accessToken) || !isAdminToken(accessToken)) {
    return { accessToken: null, refreshedToken: null };
  }

  return { accessToken, refreshedToken };
}

async function handleTripoProxy(
  request: NextRequest,
  context: { params: Promise<{ path: string[] }> }
) {
  const apiKey = process.env.TRIPO_API_KEY;
  if (!apiKey) {
    return NextResponse.json(
      { message: 'Tripo API key is not configured on the server.' },
      { status: 500 }
    );
  }

  const { accessToken, refreshedToken } = await resolveAdminToken(request);
  if (!accessToken) {
    return NextResponse.json({ message: 'Unauthorized.' }, { status: 401 });
  }

  const { path } = await context.params;
  const targetUrl = new URL(`${TRIPO_BASE_URL}/${path.join('/')}`);
  request.nextUrl.searchParams.forEach((value, key) => {
    targetUrl.searchParams.append(key, value);
  });

  const headers = new Headers();
  const contentType = request.headers.get('content-type');
  if (contentType) {
    headers.set('content-type', contentType);
  }
  headers.set('authorization', `Bearer ${apiKey}`);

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

    const response = new NextResponse(await upstream.arrayBuffer(), {
      status: upstream.status,
      headers: responseHeaders,
    });

    if (refreshedToken) {
      response.cookies.set(ACCESS_COOKIE, refreshedToken, {
        httpOnly: true,
        sameSite: 'lax',
        secure: process.env.NODE_ENV === 'production',
        path: '/',
        maxAge: 60 * 60,
      });
    }

    return response;
  } catch (error) {
    console.error('[admin/tripo] Upstream error:', error);
    return NextResponse.json(
      { message: 'Không thể kết nối tới Tripo API.' },
      { status: 502 }
    );
  }
}

export {
  handleTripoProxy as GET,
  handleTripoProxy as POST,
  handleTripoProxy as PUT,
  handleTripoProxy as PATCH,
  handleTripoProxy as DELETE,
};
