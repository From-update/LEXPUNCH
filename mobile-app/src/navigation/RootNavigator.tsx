import React from 'react';
import { createBottomTabNavigator } from '@react-navigation/bottom-tabs';
import { NavigationContainer } from '@react-navigation/native';
import { createNativeStackNavigator } from '@react-navigation/native-stack';
import { Ionicons } from '@expo/vector-icons';
import { useAuth } from '../context/AuthContext';
import { BRAND } from '../theme';

import { SplashScreen } from '../screens/SplashScreen';
import { OnboardingScreen } from '../screens/OnboardingScreen';
import { LoginScreen } from '../screens/LoginScreen';
import { ForgotPasswordScreen } from '../screens/ForgotPasswordScreen';
import { HomeScreen } from '../screens/HomeScreen';
import { FaceEnrollmentScreen } from '../screens/FaceEnrollmentScreen';
import { FaceVerificationScreen } from '../screens/FaceVerificationScreen';
import { CheckInScreen } from '../screens/CheckInScreen';
import { CheckOutScreen } from '../screens/CheckOutScreen';
import { AttendanceHistoryScreen } from '../screens/AttendanceHistoryScreen';
import { AttendanceCalendarScreen } from '../screens/AttendanceCalendarScreen';
import { LeaveApplicationScreen } from '../screens/LeaveApplicationScreen';
import { LeaveHistoryScreen } from '../screens/LeaveHistoryScreen';
import { NotificationsScreen } from '../screens/NotificationsScreen';
import { ProfileScreen } from '../screens/ProfileScreen';
import { SettingsScreen } from '../screens/SettingsScreen';

const Stack = createNativeStackNavigator();
const Tab = createBottomTabNavigator();

function MainTabs() {
  const { theme } = useAuth();
  return (
    <Tab.Navigator
      screenOptions={({ route }) => ({
        headerStyle: { backgroundColor: theme.card },
        headerTintColor: theme.text,
        tabBarStyle: { backgroundColor: theme.card, borderTopColor: theme.border },
        tabBarActiveTintColor: BRAND.primary,
        tabBarInactiveTintColor: theme.muted,
        tabBarIcon: ({ color, size }) => {
          const icons: Record<string, keyof typeof Ionicons.glyphMap> = {
            Home: 'home-outline',
            AttendanceHistory: 'time-outline',
            LeaveHistory: 'calendar-outline',
            Notifications: 'notifications-outline',
            Profile: 'person-outline',
          };
          return <Ionicons name={icons[route.name] || 'ellipse-outline'} size={size} color={color} />;
        },
      })}
    >
      <Tab.Screen name="Home" component={HomeScreen} options={{ title: 'LexPunch' }} />
      <Tab.Screen name="AttendanceHistory" component={AttendanceHistoryScreen} options={{ title: 'History' }} />
      <Tab.Screen name="LeaveHistory" component={LeaveHistoryScreen} options={{ title: 'Leaves' }} />
      <Tab.Screen name="Notifications" component={NotificationsScreen} options={{ title: 'Alerts' }} />
      <Tab.Screen name="Profile" component={ProfileScreen} options={{ title: 'Profile' }} />
    </Tab.Navigator>
  );
}

export function RootNavigator() {
  const { user, loading, onboarded, theme } = useAuth();

  if (loading) {
    return <SplashScreen />;
  }

  return (
    <NavigationContainer>
      <Stack.Navigator
        screenOptions={{
          headerStyle: { backgroundColor: theme.card },
          headerTintColor: theme.text,
        }}
      >
        {!onboarded ? (
          <Stack.Screen name="Onboarding" component={OnboardingScreen} options={{ headerShown: false }} />
        ) : !user ? (
          <>
            <Stack.Screen name="Login" component={LoginScreen} options={{ headerShown: false }} />
            <Stack.Screen name="ForgotPassword" component={ForgotPasswordScreen} options={{ title: 'Forgot Password' }} />
          </>
        ) : (
          <>
            <Stack.Screen name="MainTabs" component={MainTabs} options={{ headerShown: false }} />
            <Stack.Screen name="FaceEnrollment" component={FaceEnrollmentScreen} options={{ title: 'Face Enrollment' }} />
            <Stack.Screen name="FaceVerification" component={FaceVerificationScreen} options={{ title: 'Face Verification' }} />
            <Stack.Screen name="CheckIn" component={CheckInScreen} options={{ title: 'Verified Check-In' }} />
            <Stack.Screen name="CheckOut" component={CheckOutScreen} options={{ title: 'Verified Check-Out' }} />
            <Stack.Screen name="AttendanceCalendar" component={AttendanceCalendarScreen} options={{ title: 'Attendance Calendar' }} />
            <Stack.Screen name="LeaveApplication" component={LeaveApplicationScreen} options={{ title: 'Apply for Leave' }} />
            <Stack.Screen name="Settings" component={SettingsScreen} options={{ title: 'Settings' }} />
          </>
        )}
      </Stack.Navigator>
    </NavigationContainer>
  );
}
