import 'package:flutter/widgets.dart';
import 'package:flutter_hbb/common/widgets/gestures.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  test('two fingers scroll independently on both axes', () {
    final motion = TwoFingerMotion();
    Offset drag(double x, double y) => motion.update(
        ScaleUpdateDetails(pointerCount: 2, focalPointDelta: Offset(x, y)));

    expect(drag(3, -2), Offset.zero);
    expect(drag(2, 0), const Offset(1, 0));
    expect(drag(0, -3), const Offset(0, -1));
    expect(drag(-6, 8), const Offset(-1, 1));
  });

  test('pinch suppresses wheel events until the next gesture', () {
    final motion = TwoFingerMotion();
    Offset pinch(double scale) => motion.update(ScaleUpdateDetails(
        pointerCount: 2, scale: scale, focalPointDelta: const Offset(8, 9)));

    expect(pinch(1.1), Offset.zero);
    expect(motion.pinching, isTrue);
    expect(pinch(1), Offset.zero);
    motion.reset();
    expect(pinch(1), const Offset(1, 1));
  });

  test('finger spacing can drift during a vertical scroll', () {
    final motion = TwoFingerMotion();
    Offset drag(double scale) => motion.update(ScaleUpdateDetails(
        pointerCount: 2, scale: scale, focalPointDelta: const Offset(0, 6)));

    expect(drag(1), const Offset(0, 1));
    expect(drag(1.06), const Offset(0, 1));
    expect(motion.pinching, isFalse);
  });

  testWidgets('staggered horizontal moves scroll and a new pinch only zooms',
      (tester) async {
    final motion = TwoFingerMotion();
    final wheels = <Offset>[];
    var zoomed = false;
    await tester.pumpWidget(RawGestureDetector(
      behavior: HitTestBehavior.opaque,
      gestures: {
        CustomTouchGestureRecognizer:
            GestureRecognizerFactoryWithHandlers<CustomTouchGestureRecognizer>(
          () => CustomTouchGestureRecognizer(),
          (gesture) {
            gesture.twoFingerMotion = motion;
            gesture.onTwoFingerScaleEnd = (_) => motion.reset();
            gesture.onTwoFingerScaleUpdate = (d) {
              final wheel = motion.update(d);
              if (motion.pinching) zoomed = true;
              if (wheel != Offset.zero) wheels.add(wheel);
            };
          },
        ),
      },
      child: const SizedBox.expand(),
    ));
    Future<void> move(double left, double right) async {
      final a = await tester.startGesture(const Offset(100, 100));
      final b = await tester.startGesture(const Offset(200, 100));
      await a.moveBy(Offset(left / 2, 0));
      await a.moveBy(Offset(left / 2, 0));
      await b.moveBy(Offset(right, 0));
      await b.up();
      final beforeTap = wheels.length;
      await tester.tapAt(const Offset(710, 410));
      expect(wheels, hasLength(beforeTap));
      await a.up();
      await tester.pump(const Duration(milliseconds: 250));
    }

    for (final direction in [-1.0, 1.0]) {
      await move(12 * direction, 16 * direction);
      expect(zoomed, isFalse);
      expect(wheels, isNotEmpty);
      expect(wheels, everyElement(Offset(direction, 0)));
      wheels.clear();
    }
    await move(-20, 24);
    expect(zoomed, isTrue);
    expect(wheels, isEmpty);
  });

  testWidgets(
      'a third finger switches from wheel to canvas without stray updates',
      (tester) async {
    final recognizer = CustomTouchGestureRecognizer();
    addTearDown(recognizer.dispose);
    final updates = <String>[];
    recognizer.onTwoFingerScaleUpdate = (_) => updates.add('wheel');
    recognizer.onThreeFingerPanUpdate = (_) => updates.add('canvas');
    void move(int count) => recognizer.onUpdate!(ScaleUpdateDetails(
        pointerCount: count, focalPointDelta: const Offset(6, 0)));

    move(2);
    move(3);
    move(2);
    expect(updates, ['wheel', 'canvas']);
    await tester.pump(const Duration(milliseconds: 120));
    move(2);
    await tester.pump(const Duration(milliseconds: 90));
    move(2);
    expect(updates, ['wheel', 'canvas', 'wheel']);
  });

  testWidgets('three fingers pan but lifting and tapping again does not',
      (tester) async {
    final motions = <int>[];
    var canvas = Offset.zero;
    await tester.pumpWidget(RawGestureDetector(
      behavior: HitTestBehavior.opaque,
      gestures: {
        CustomTouchGestureRecognizer:
            GestureRecognizerFactoryWithHandlers<CustomTouchGestureRecognizer>(
          () => CustomTouchGestureRecognizer(),
          (gesture) {
            gesture.twoFingerMotion = TwoFingerMotion();
            gesture.onTwoFingerScaleUpdate = (_) => motions.add(2);
            gesture.onThreeFingerPanUpdate = (d) {
              canvas += d.delta;
              motions.add(3);
            };
          },
        ),
      },
      child: const SizedBox.expand(),
    ));
    final a = await tester.startGesture(const Offset(100, 100), pointer: 1);
    final b = await tester.startGesture(const Offset(200, 100), pointer: 2);
    await a.moveBy(const Offset(0, 45));
    await b.moveBy(const Offset(0, 45));
    expect(motions.last, 2);
    final c = await tester.startGesture(const Offset(300, 145), pointer: 3);
    await c.moveBy(const Offset(70, 0));
    await b.moveBy(const Offset(70, 0));
    expect(motions.last, 3);
    expect(canvas.dx, greaterThan(0));
    final afterDrag = canvas;
    await c.up();
    await tester.tapAt(const Offset(710, 410), pointer: 4);
    await b.up();
    await a.up();
    await tester.tapAt(const Offset(620, 310), pointer: 5);
    await tester.pump(const Duration(milliseconds: 250));
    expect(canvas, afterDrag);
  });
}
