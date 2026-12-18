'use client';

import { useEffect, useRef } from 'react';

export default function HomePage() {
  const rootRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    let disposed = false;
    let cleanup: (() => void) | undefined;

    void import('../game/main').then(({ mountGame }) => {
      if (disposed || !rootRef.current) return;
      cleanup = mountGame(rootRef.current);
    });

    return () => {
      disposed = true;
      cleanup?.();
    };
  }, []);

  return <div id="game-root" ref={rootRef} />;
}
