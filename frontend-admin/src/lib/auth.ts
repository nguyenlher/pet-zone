export const API_GATEWAY_URL = (
  process.env.API_GATEWAY_URL ||
  process.env.NEXT_PUBLIC_API_GATEWAY_URL ||
  'http://localhost:8090'
)
  .replace(/\/+$/, '')
  .replace(/\/api$/, '');

export const ACCESS_COOKIE = 'admin_access_token';
export const REFRESH_COOKIE = 'admin_refresh_token';

export interface AdminUserInfo {
  sub?: string;
  email?: string;
  name?: string;
  preferred_username?: string;
  roles: string[];
}

interface JwtPayload {
  sub?: string;
  email?: string;
  name?: string;
  preferred_username?: string;
  exp?: number;
  roles?: string[];
  realm_access?: { roles?: string[] };
  resource_access?: Record<string, { roles?: string[] }>;
}

export function decodeJwtPayload(token: string): JwtPayload | null {
  try {
    const parts = token.split('.');
    if (parts.length < 2) return null;
    const base64Url = parts[1];
    const base64 = base64Url.replace(/-/g, '+').replace(/_/g, '/');
    const padded = base64.padEnd(base64.length + ((4 - (base64.length % 4)) % 4), '=');
    const binary = atob(padded);
    const bytes = Uint8Array.from(binary, (c) => c.charCodeAt(0));
    const jsonPayload = new TextDecoder().decode(bytes);
    return JSON.parse(jsonPayload) as JwtPayload;
  } catch {
    return null;
  }
}

export function getRolesFromToken(token: string): string[] {
  const decoded = decodeJwtPayload(token);
  if (!decoded) return [];

  const realmRoles: string[] = decoded.realm_access?.roles || [];
  const clientRoles: string[] = [];
  if (decoded.resource_access) {
    Object.values(decoded.resource_access).forEach((client) => {
      if (Array.isArray(client?.roles)) {
        clientRoles.push(...client.roles);
      }
    });
  }
  const directRoles: string[] = Array.isArray(decoded.roles) ? decoded.roles : [];

  return Array.from(new Set([...realmRoles, ...clientRoles, ...directRoles]));
}

export function isAdminToken(token: string): boolean {
  const roles = getRolesFromToken(token);
  return roles.includes('ADMIN') || roles.includes('admin');
}

export function isTokenExpired(token: string, skewSeconds = 15): boolean {
  const decoded = decodeJwtPayload(token);
  if (!decoded || typeof decoded.exp !== 'number') return true;
  const now = Math.floor(Date.now() / 1000);
  return decoded.exp <= now + skewSeconds;
}

export function getUserInfoFromToken(token: string): AdminUserInfo | null {
  const decoded = decodeJwtPayload(token);
  if (!decoded) return null;
  return {
    sub: decoded.sub,
    email: decoded.email,
    name: decoded.name || decoded.preferred_username,
    preferred_username: decoded.preferred_username,
    roles: getRolesFromToken(token),
  };
}
