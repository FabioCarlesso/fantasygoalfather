import { House, Radio, Shirt, Store, Trophy, type LucideIcon } from 'lucide-react';

export interface NavItem {
  to: string;
  label: string;
  Icon: LucideIcon;
}

/** Itens da navegação principal, na ordem do protótipo da #35. */
export const NAV_ITEMS: NavItem[] = [
  { to: '/', label: 'Início', Icon: House },
  { to: '/mercado', label: 'Mercado', Icon: Store },
  { to: '/escalacao', label: 'Escalação', Icon: Shirt },
  { to: '/parciais', label: 'Parciais', Icon: Radio },
  { to: '/liga', label: 'Liga', Icon: Trophy },
];
