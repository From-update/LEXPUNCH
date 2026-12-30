import type { ExpoConfig, ConfigContext } from 'expo/config';
import { AndroidConfig, withAndroidManifest } from 'expo/config-plugins';

const withCleartextHttp = (config: ExpoConfig): ExpoConfig =>
  withAndroidManifest(config, (modConfig) => {
    const app = AndroidConfig.Manifest.getMainApplicationOrThrow(modConfig.modResults);
    app.$['android:usesCleartextTraffic'] = 'true';
    return modConfig;
  });

export default ({ config }: ConfigContext): ExpoConfig =>
  withCleartextHttp({
    ...config,
    name: 'LexPunch',
    slug: 'lexpunch',
    version: '1.0.0',
    orientation: 'portrait',
    icon: './assets/icon.png',
    scheme: 'lexpunch',
    userInterfaceStyle: 'automatic',
    ios: {
      supportsTablet: false,
      bundleIdentifier: 'com.lexiontech.lexpunch',
      infoPlist: {
        NSCameraUsageDescription: 'LexPunch requires front camera access for face enrollment and verified attendance check-in/out.',
        NSLocationWhenInUseUsageDescription: 'LexPunch verifies that your attendance punch occurs inside your authorized workplace geofence.',
      },
    },
    android: {
      package: 'com.lexiontech.lexpunch',
      adaptiveIcon: {
        foregroundImage: './assets/adaptive-icon.png',
        backgroundColor: '#651A8A',
      },
      permissions: [
        'CAMERA',
        'ACCESS_FINE_LOCATION',
        'ACCESS_COARSE_LOCATION',
        'POST_NOTIFICATIONS',
      ],
    },
    plugins: [
      [
        'expo-splash-screen',
        {
          image: './assets/splash-icon.png',
          imageWidth: 200,
          resizeMode: 'contain',
          backgroundColor: '#651A8A',
        },
      ],
      'expo-dev-client',
      'expo-secure-store',
      [
        'expo-camera',
        {
          cameraPermission: 'Allow LexPunch to access your front camera for biometric attendance verification.',
        },
      ],
      [
        'expo-location',
        {
          locationWhenInUsePermission: 'Allow LexPunch to verify your workplace radius during check-in and check-out.',
        },
      ],
      'expo-notifications',
    ],
    extra: {
      apiBaseUrl: process.env.EXPO_PUBLIC_API_BASE_URL || undefined,
      eas: {
        projectId: 'pending-eas-project-id',
      },
    },
  });
