import React from 'react';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { BiometricCameraPunchFlow } from '../components/BiometricCameraPunchFlow';

export function CheckOutScreen({ navigation }: NativeStackScreenProps<any, 'CheckOut'>) {
  return <BiometricCameraPunchFlow mode="CHECK_OUT" onCompleted={() => navigation.goBack()} />;
}
