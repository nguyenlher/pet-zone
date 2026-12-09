import type { NextConfig } from 'next';

const nextConfig: NextConfig = {
  images: {
    remotePatterns: [
      {
        protocol: 'https',
        hostname: 'res.cloudinary.com',
      },
      {
        protocol: 'https',
        hostname: 'images.unsplash.com',
      },
    ],
  },
  async rewrites() {
    return [
      {
        source: '/tripo-api/:path*',
        destination: 'https://api.tripo3d.ai/v2/openapi/:path*',
      },
    ];
  },
};

export default nextConfig;
