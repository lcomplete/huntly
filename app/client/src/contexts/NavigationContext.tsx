import React, { createContext, useContext, useEffect, useState, ReactNode } from 'react';
import { useLocation } from "react-router-dom";
import { APP_VERSION } from "../env";
import { updateVersionNotice } from "../domain/releases";

export type PrimaryNavItem = 'home' | 'saved' | 'feeds' | 'x' | 'github' | 'settings';

interface NavigationContextType {
  activeNav: PrimaryNavItem | null;
  setActiveNav: (nav: PrimaryNavItem | null) => void;
  hasNewVersion: boolean;
}

const NavigationContext = createContext<NavigationContextType | undefined>(undefined);

export const NavigationProvider: React.FC<{ children: ReactNode }> = ({ children }) => {
  const [activeNav, setActiveNav] = useState<PrimaryNavItem | null>('home');
  const [hasNewVersion, setHasNewVersion] = useState(false);
  const inAbout = useLocation().pathname === "/settings/about";

  useEffect(() => {
    const sync = () => setHasNewVersion(updateVersionNotice(APP_VERSION, inAbout));
    sync();
    window.addEventListener("storage", sync);
    return () => window.removeEventListener("storage", sync);
  }, [inAbout]);

  return (
    <NavigationContext.Provider value={{ activeNav, setActiveNav, hasNewVersion }}>
      {children}
    </NavigationContext.Provider>
  );
};

export const useNavigation = () => {
  const context = useContext(NavigationContext);
  if (!context) {
    throw new Error('useNavigation must be used within a NavigationProvider');
  }
  return context;
};
