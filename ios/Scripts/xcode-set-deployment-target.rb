#
#  xcode-set-deployment-target.rb
#  SovaAI · Проект Xcode
#
#  Что делает: в конфигурациях таргета приложения GlassesVoice ставит IPHONEOS_DEPLOYMENT_TARGET = значение
#  (по умолчанию "$(SOVA_IOS_DEPLOYMENT_TARGET)" — число живёт в Configuration/Features.xcconfig).
#  Зачем: минимальная iOS меняется одной строкой xcconfig, без ручной правки pbxproj (ADR-0009, ADR-0026,
#  владелец 11.10: минимум iOS 18.0). Тесты, UI-тесты и часы не трогаются — у них своё число.
#  Связи: запускать через Scripts/xcode-set-deployment-target.sh (берёт gem xcodeproj из vendor/bundle).
#  Пример: Scripts/xcode-set-deployment-target.sh
#          Scripts/xcode-set-deployment-target.sh 26.0   # откат на прежнее число
#
require 'xcodeproj'

project_path, value = ARGV
abort 'usage: xcode-set-deployment-target.rb <project> [значение]' unless project_path
value ||= '$(SOVA_IOS_DEPLOYMENT_TARGET)'
project = Xcodeproj::Project.open(project_path)
target = project.targets.find { |t| t.name == 'GlassesVoice' } or abort 'нет таргета GlassesVoice'
# gem находит конфигурации таргета по UUID, а меняется только их строка в тексте: project.save переписал бы
# весь файл (пустые exceptions у синхронизированных папок — 11.10), а диф должен быть в 2 строки.
pbxproj = File.join(project_path, 'project.pbxproj')
text = File.read(pbxproj)
target.build_configurations.each do |config|
  start = text.index("\t\t#{config.uuid} /* #{config.name} */ = {") or abort "нет блока #{config.uuid}"
  finish = text.index("\n\t\t};", start)
  block = text[start...finish]
  line = /IPHONEOS_DEPLOYMENT_TARGET = [^;]+;/
  abort "в #{config.name} нет IPHONEOS_DEPLOYMENT_TARGET" unless block =~ line
  quoted = value.match?(/\A[\w.]+\z/) ? value : "\"#{value}\""
  text[start...finish] = block.sub(line, "IPHONEOS_DEPLOYMENT_TARGET = #{quoted};")
  puts "#{target.name}/#{config.name}: #{config.build_settings['IPHONEOS_DEPLOYMENT_TARGET']} → #{value}"
end
File.write(pbxproj, text)
