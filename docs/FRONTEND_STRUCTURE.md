# Frontend Structure

Cả hai app (`frontend-client`, `frontend-admin`) đều dùng **Next.js 16 App Router**
và chia sẻ cùng quy ước thư mục. Mục tiêu: thêm/sửa page ở app nào cũng biết đặt file ở đâu.

## Cấu trúc chung

```text
src/
├── app/                 # Chỉ chứa route (page.tsx, layout.tsx, route.ts)
├── components/
│   ├── pages/           # Page-level client view (component lớn của từng route)
│   ├── providers/       # React context / QueryClient provider
│   ├── ui/              # Component trình bày dùng lại (button, card, modal...)
│   └── <domain>/        # Component theo nghiệp vụ (product, order, pet...)
├── constants/           # Hằng số, cấu hình tĩnh
├── hooks/               # Custom hooks (data fetching, form, polling...)
├── lib/                 # Helper server/client dùng chung (auth, format...)
├── services/            # Lớp gọi API, mapper dữ liệu
└── types/               # Type/interface dùng chung
```

## frontend-client

```text
src/
├── app/                     # Route customer: /, /category/[slug], /checkout, /order/[id]...
├── components/
│   ├── sections/            # Section của landing page
│   ├── ui/                  # UI dùng lại
│   ├── providers/           # AuthProvider, ApiStatusProvider
│   ├── 3d/                  # Three.js / model 3D
│   └── <domain>/            # category, checkout, order, payment, studio
├── constants/
├── context/                 # CartContext
├── services/                # apiClient + service theo domain
├── store/                   # Zustand store
├── types/
└── auth.ts                  # Cấu hình Auth.js / NextAuth (quy ước của NextAuth)
```

- Port dev: `3000`
- Gọi backend: rewrite `/api/backend/*` → API Gateway (xem `next.config.ts`).

## frontend-admin

```text
src/
├── app/
│   ├── (admin)/             # Route được bảo vệ, dùng AdminShell
│   │   ├── page.tsx         # /
│   │   ├── orders/
│   │   ├── customers/
│   │   └── items/{pets,products}/
│   ├── login/               # Trang đăng nhập (ngoài AdminShell)
│   └── api/                 # BFF: auth/login, auth/logout, auth/me, proxy, tripo
├── components/
│   ├── pages/               # DashboardPage, OrdersPage, PetsPage...
│   ├── providers/           # QueryProvider
│   └── *.jsx                # Component nghiệp vụ (modal, drawer, table...)
├── constants/
├── hooks/                   # useOrders, usePets, useProducts, useUsers, useTripo...
├── lib/                     # auth.ts: JWT/cookie/role helper
├── services/                # axios instance + service theo domain
└── types/                   # (thêm khi cần type dùng chung)
```

- Port dev: `3001`
- Gọi backend: axios `baseURL: /api/proxy` → route handler `src/app/api/proxy/[...path]`
  tự gắn access token, tự refresh token và set lại cookie.
- Gọi Tripo 3D: `tripoService` gọi `/api/tripo/*`; route handler
  `src/app/api/tripo/[...path]` kiểm tra session admin rồi mới gắn
  `TRIPO_API_KEY` (server-only, không dùng prefix `NEXT_PUBLIC_`).
- `src/middleware.ts` chặn route chưa đăng nhập và kiểm tra role `ADMIN`.

## Quy ước

1. `src/app/**` chỉ khai báo route và metadata; không nhồi logic UI lớn.
2. Page-level view đặt ở `src/components/pages/`, import vào `app` bằng alias `@/`.
3. Luôn dùng alias `@/...` cho import nội bộ; tránh `../../`.
4. Component dùng hook/event phải có `'use client'` ở file gốc hoặc được import
   từ một client component.
5. Service là nơi duy nhất gọi HTTP; component/hook không gọi trực tiếp backend.
6. Không commit `.env`, `.env.prod`, `.env copy`; chỉ commit `.env.example`.
