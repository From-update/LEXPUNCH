import Constants, { ExecutionEnvironment } from 'expo-constants';
import * as Device from 'expo-device';
import { Platform } from 'react-native';
import { mobileApi } from './api';

const isExpoGo = Constants.executionEnvironment === ExecutionEnvironment.StoreClient;

if (!isExpoGo) {
  // Avoid triggering Expo Go SDK 53+ remote-push warning while keeping full notification support in native/dev builds.
  void import('expo-notifications')
    .then((Notifications) => {
      Notifications.setNotificationHandler({
        handleNotification: async () => ({
          shouldShowAlert: true,
          shouldPlaySound: true,
          shouldSetBadge: true,
          shouldShowBanner: true,
          shouldShowList: true,
        }),
      });
    })
    .catch(() => {});
}

export async function registerDeviceForPushAsync(deviceIdentifier: string): Promise<void> {
  let fcmToken: string | undefined;
  if (Device.isDevice && !isExpoGo) {
    try {
      const Notifications = await import('expo-notifications');
      const { status: existingStatus } = await Notifications.getPermissionsAsync();
      let finalStatus = existingStatus;
      if (existingStatus !== 'granted') {
        const { status } = await Notifications.requestPermissionsAsync();
        finalStatus = status;
      }
      if (finalStatus === 'granted') {
        const pushToken = await Notifications.getDevicePushTokenAsync();
        fcmToken = String(pushToken.data);
      }
    } catch {
      // FCM/APNs credentials pending native Firebase setup
    }
  }

  try {
    await mobileApi.post('/devices/register', {
      deviceIdentifier,
      platform: Platform.OS === 'ios' ? 'IOS' : 'ANDROID',
      deviceModel: Device.modelName || 'Mobile Device',
      osVersion: String(Platform.Version),
      appVersion: '1.0.0',
      fcmToken: fcmToken || null,
    });
  } catch {
    // Non-blocking device registration
  }
}
