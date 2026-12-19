import React from 'react';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { BiometricCameraPunchFlow } from '../components/BiometricCameraPunchFlow';

export function CheckInScreen({ navigation }: NativeStackScreenProps<any, 'CheckIn'>) {
  return <BiometricCameraPunchFlow mode="CHECK_IN" onCompleted={() => navigation.goBack()} />;
}
