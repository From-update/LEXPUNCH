export const BRAND = {
  primary: '#AB2CB3',
  secondary: '#651A8A',
  accent: '#D946EF',
  dark: '#17151D',
  light: '#F8F7FA',
  emerald: '#10B981',
  amber: '#F59E0B',
  rose: '#EF4444',
};

export interface AppTheme {
  isDark: boolean;
  bg: string;
  card: string;
  text: string;
  muted: string;
  border: string;
  primary: string;
  secondary: string;
  accent: string;
}

export const lightTheme: AppTheme = {
  isDark: false,
  bg: '#F8F7FA',
  card: '#FFFFFF',
  text: '#17151D',
  muted: '#64748B',
  border: '#E9E2F3',
  primary: BRAND.primary,
  secondary: BRAND.secondary,
  accent: BRAND.accent,
};

export const darkTheme: AppTheme = {
  isDark: true,
  bg: '#17151D',
  card: '#211E29',
  text: '#F8F7FA',
  muted: '#94A3B8',
  border: '#322C42',
  primary: BRAND.primary,
  secondary: BRAND.secondary,
  accent: BRAND.accent,
};
