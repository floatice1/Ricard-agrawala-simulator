import React from 'react';
import { Outlet } from 'react-router-dom';

export const DefaultLayout: React.FC = () => (
  <div
    className="bg-appBg font-ui text-slate-100"
    style={{ display: 'flex', flexDirection: 'column', height: '100vh', overflow: 'hidden' }}
  >
    <Outlet />
  </div>
);
