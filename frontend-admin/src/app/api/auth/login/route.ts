import { NextRequest, NextResponse } from 'next/server';
import {
  API_GATEWAY_URL,
  ACCESS_COOKIE,
  REFRESH_COOKIE,
  isAdminToken,
  getUserInfoFromToken,
} from '@/lib/auth';

export async function POST(request: NextRequest) {
  try {
    const body = await request.json();

    const upstream = await fetch(`${API_GATEWAY_URL}/api/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    });

    const data = await upstream.json().catch(() => ({}));

    if (!upstream.ok) {
      return NextResponse.json(
        { message: data?.message || 'Tên đăng nhập hoặc mật khẩu không chính xác.' },
        { status: upstream.status }
      );
    }

    const { access_token, refresh_token } = data;
    if (!access_token) {
      return NextResponse.json(
        { message: 'Phản hồi không hợp lệ từ máy chủ xác thực.' },
        { status: 502 }
      );
    }

    if (!isAdminToken(access_token)) {
      const info = getUserInfoFromToken(access_token);
      const roles = info?.roles?.join(', ') || 'none';
      return NextResponse.json(
        {
          message: `Truy cập bị từ chối. Yêu cầu quyền Quản trị viên (Admin). Vai trò hiện tại: ${roles}`,
        },
        { status: 403 }
      );
    }

    const user = getUserInfoFromToken(access_token);
    const response = NextResponse.json({ user });
    const isProd = process.env.NODE_ENV === 'production';

    response.cookies.set(ACCESS_COOKIE, access_token, {
      httpOnly: true,
      sameSite: 'lax',
      secure: isProd,
      path: '/',
      maxAge: 60 * 60, // 1 hour
    });

    if (refresh_token) {
      response.cookies.set(REFRESH_COOKIE, refresh_token, {
        httpOnly: true,
        sameSite: 'lax',
        secure: isProd,
        path: '/',
        maxAge: 60 * 60 * 24 * 7, // 7 days
      });
    }

    return response;
  } catch (error) {
    console.error('[admin/login] Error:', error);
    return NextResponse.json(
      { message: 'Không thể kết nối đến máy chủ xác thực.' },
      { status: 500 }
    );
  }
}
