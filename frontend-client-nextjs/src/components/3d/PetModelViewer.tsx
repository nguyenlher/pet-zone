'use client';

import React, { useState, useEffect, Suspense } from 'react';
import { Canvas } from '@react-three/fiber';
import { ContactShadows, Environment, OrbitControls } from '@react-three/drei';
import { RealPet3DModel } from './RealPet3DModel';
import { PET_3D_MODELS, Pet3DModelItem } from '@/constants/pet3dModels';
import { RotateCw, Shuffle } from 'lucide-react';

const ZERO_MOUSE_POS = { x: 0, y: 0 };

export const PetModelViewer: React.FC = () => {
  const [petIndex, setPetIndex] = useState<number>(0);
  const [isClient, setIsClient] = useState(false);

  useEffect(() => {
    setIsClient(true);
    const randomIndex = Math.floor(Math.random() * PET_3D_MODELS.length);
    setPetIndex(randomIndex);
  }, []);

  const handleNextPet = (e: React.MouseEvent) => {
    e.stopPropagation();
    setPetIndex((prev) => {
      let next = Math.floor(Math.random() * PET_3D_MODELS.length);
      if (next === prev) {
        next = (prev + 1) % PET_3D_MODELS.length;
      }
      return next;
    });
  };

  const currentPet: Pet3DModelItem = PET_3D_MODELS[petIndex] || PET_3D_MODELS[0];

  return (
    <div className="relative w-full h-[460px] sm:h-[520px] lg:h-[600px] rounded-3xl bg-gradient-to-br from-[#F8F5F0] to-[#EFEAE2] overflow-hidden select-none group">
      {/* Floating 3D Badge: Pet Name & Breed */}
      <div className="absolute top-4 left-4 z-10 flex flex-col gap-1.5 pointer-events-none">
        <div className="inline-flex items-center gap-2 px-3.5 py-1.5 rounded-full bg-white/95 backdrop-blur-sm border border-[#1E1B18]/10 text-xs font-bold text-[#1E1B18] shadow-sm">
          <span className="w-2 h-2 rounded-full bg-[#C85A32]" />
          <span>{currentPet.name} — {currentPet.breed}</span>
          <span className="text-[11px] px-2 py-0.5 rounded-full bg-[#EFEAE2] text-[#1E1B18] font-semibold">
            {currentPet.type === 'DOG' ? 'Chó' : 'Mèo'} 3D
          </span>
        </div>
        <span className="text-xs font-medium text-[#5C5650] pl-1 flex items-center gap-1.5">
          <RotateCw className="w-3.5 h-3.5 text-[#C85A32]" />
          Nhấn giữ và kéo để xoay 360°
        </span>
      </div>

      {/* Button: Change Pet */}
      <div className="absolute top-4 right-4 z-10">
        <button
          type="button"
          onClick={handleNextPet}
          className="inline-flex items-center gap-1.5 min-h-[40px] px-4 py-1.5 rounded-full bg-white/95 backdrop-blur-sm hover:bg-white text-[#1E1B18] border border-[#1E1B18]/10 text-xs font-semibold transition-colors cursor-pointer shadow-sm"
          title="Xem ngẫu nhiên bé thú cưng khác"
        >
          <Shuffle className="w-3.5 h-3.5 text-[#C85A32]" />
          <span>Đổi mẫu</span>
        </button>
      </div>

      {/* 3D Canvas */}
      {isClient ? (
        <Canvas
          camera={{ position: [0, 1.2, 4.2], fov: 45 }}
          className="w-full h-full cursor-grab active:cursor-grabbing touch-pan-y"
          gl={{ antialias: true, alpha: true }}
        >
          <ambientLight intensity={1.1} />
          <directionalLight position={[5, 8, 5]} intensity={1.5} castShadow />
          <directionalLight position={[-5, 3, -2]} intensity={0.8} color="#FFF5EA" />
          <pointLight position={[0, 3, 2]} intensity={0.6} />

          <Suspense fallback={null}>
            <RealPet3DModel
              key={currentPet.id}
              modelUrl={currentPet.modelUrl}
              mousePos={ZERO_MOUSE_POS}
              autoRotate={false}
              scaleMultiplier={currentPet.scale || 1}
            />
            <ContactShadows
              position={[0, -0.4, 0]}
              opacity={0.45}
              scale={5}
              blur={2.4}
              far={4}
            />
            <Environment preset="city" />
          </Suspense>

          <OrbitControls
            enableRotate={true}
            enableZoom={false}
            enablePan={false}
            enableDamping={true}
            dampingFactor={0.08}
            minPolarAngle={Math.PI / 4}
            maxPolarAngle={Math.PI / 2 + 0.15}
          />
        </Canvas>
      ) : (
        <div className="w-full h-full flex items-center justify-center">
          <div className="animate-pulse flex flex-col items-center gap-2 text-[#5C5650]">
            <RotateCw className="w-8 h-8 animate-spin text-[#C85A32]" />
            <span className="text-sm">Đang nạp mô hình 3D...</span>
          </div>
        </div>
      )}
    </div>
  );
};
