import React from 'react';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { BiometricCameraPunchFlow } from '../components/BiometricCameraPunchFlow';

export function FaceVerificationScreen({ navigation }: NativeStackScreenProps<any, 'FaceVerification'>) {
  return <BiometricCameraPunchFlow mode="VERIFY_ONLY" onCompleted={() => navigation.goBack()} />;
}
