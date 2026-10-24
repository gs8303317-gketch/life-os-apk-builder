import 'package:flutter/material.dart';

void main() => runApp(SelftestApp());

class SelftestApp extends StatelessWidget {
  @override
  Widget build(BuildContext context) {
    String title = 'Dart 2 self-test';
    return MaterialApp(home: Scaffold(body: Center(child: Text(title))));
  }
}
