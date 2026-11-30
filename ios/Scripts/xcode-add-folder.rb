#
#  xcode-add-folder.rb
#  SovaAI · Проект Xcode
#
#  Что делает: добавляет в GlassesVoice.xcodeproj новую синхронизированную папку (PBXFileSystemSynchronizedRootGroup)
#  в нужную группу, на нужное место и в нужные таргеты.
#  Зачем: файлы внутри синхронизированных папок подхватываются сами, а новый слой (папка верхнего уровня)
#  добавляется одной командой, без ручной правки pbxproj (ADR-0009).
#  Связи: запускать через Scripts/xcode-add-folder.sh (берёт gem xcodeproj из vendor/bundle).
#  Пример: Scripts/xcode-add-folder.sh GlassesVoice DesignSystem GlassesVoice --after Features
#          Scripts/xcode-add-folder.sh / Contracts GlassesVoice,GlassesVoiceWatch,GlassesVoiceUITests --after Shared
#
require 'xcodeproj'

project_path, parent, folder, targets_arg, *rest = ARGV
abort 'usage: xcode-add-folder.rb <project> <группа|/> <папка> <таргет,таргет> [--after <соседняя папка>]' unless targets_arg
after = rest[rest.index('--after') + 1] if rest.include?('--after')
project = Xcodeproj::Project.open(project_path)
group = parent == '/' ? project.main_group : project.main_group.children.find { |c| c.display_name == parent }
abort "нет группы #{parent}" unless group
abort "папка #{folder} уже есть в #{parent}" if group.children.any? { |c| c.display_name == folder }
root = project.new(Xcodeproj::Project::Object::PBXFileSystemSynchronizedRootGroup)
root.path = folder
root.source_tree = '<group>'
group.children << root
if after
  sibling = group.children.find { |c| c.display_name == after }
  abort "нет соседней папки #{after}" unless sibling
  group.children.move(root, group.children.index(sibling) + 1)
end
targets_arg.split(',').each do |name|
  target = project.targets.find { |t| t.name == name } or abort "нет таргета #{name}"
  target.file_system_synchronized_groups << root
end
project.save
puts "добавлена папка #{parent}/#{folder} → #{targets_arg}"
